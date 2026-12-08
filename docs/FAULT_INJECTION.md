# Desafio 2 - Fault Injection

## Técnica utilizada

As falhas são injetadas **com a aplicação inteira rodando**: servidor HTTP real e PostgreSQL 17 via Testcontainers, nas mesmas condições dos outros testes. O ponto de injeção é o `AgendamentoRepository`, a fronteira entre a regra de negócio e o banco:

- O repositório é substituído por um **spy do Mockito** (`@MockitoSpyBean`). Sem falha programada, cada chamada vai para o repositório real.
- Em cada cenário, o spy é programado para **lançar uma exceção** ou **atrasar a resposta** no método escolhido. Pode fazer isso antes ou depois de executar o método real.
- As falhas são **transitórias**: a primeira chamada falha e as seguintes funcionam. Assim, o teste também verifica a **recuperação**.
- A **consistência dos dados** é conferida direto no banco, com `JdbcTemplate`, sem passar pelo spy nem pela API.
- As requisições são feitas por **HTTP**, e a resposta é validada como um cliente a veria.

Código: [`FaultInjectionTest.java`](../src/test/java/br/pucminas/agendafacil/faultinjection/FaultInjectionTest.java)

## Resumo

| ID | Funcionalidade | Ponto de injeção | Falha | Resultado |
|---|---|---|---|---|
| FI-01a | RF02 Agendar | `saveAndFlush` | Exceção de banco **antes** do INSERT | ✅ 500, nada gravado |
| FI-01b | RF02 Agendar | `saveAndFlush` | Exceção **depois** do INSERT, antes do commit | ✅ 500, rollback completo |
| FI-02 | RF04 Cancelar | `saveAndFlush` no cancelamento | Exceção ao atualizar o status | ✅ 500, continua CONFIRMADO |
| FI-03 | RF05 Disponibilidade | `confirmadosEntre` | **Latência** de 1 s na consulta | ⚠️ Correto, mas sem timeout e com o pool esgotado |
| FI-04a | RN04 Conflito | `existeConflito` | Latência que expõe a **condição de corrida** | ✅ Com a constraint: 1 gravado, 19 recusados |
| FI-04b | RN04 Conflito | `existeConflito` | Idem, **sem** a exclusion constraint | ❌ 10 agendamentos no mesmo horário (defeito demonstrado) |

---

## FI-01: falha na persistência do agendamento (RF02 / RN07)

**1. Funcionalidade e ponto.** `POST /appointments`. A falha acontece em `AgendamentoService.criar()`, na chamada `agendamentos.saveAndFlush(...)`, que é executada depois de todas as validações (RN01 a RN04, RN08 e RN09).

**2. Falha introduzida.**
- **FI-01a:** `DataAccessResourceFailureException` no lugar da gravação, como se a conexão com o banco tivesse caído.
- **FI-01b:** o INSERT real é executado (o registro chega ao banco, dentro da transação) e **logo depois** a exceção é lançada. Isso simula um erro entre a gravação e o commit, o caso mais perigoso para a consistência.

**3. Comportamento esperado.**
- Resposta 500 com a mensagem padrão, sem stack trace nem detalhes internos.
- Nada gravado, nem registro parcial (RN07).
- O horário continua disponível.
- Uma nova tentativa, sem falha, funciona normalmente.

**4. Teste.** `fi01a_falhaAntesDeGravar` e `fi01b_falhaDepoisDoInsert`.

**5. Resultado observado.**
```
[FI-01a] resposta com falha injetada: HTTP 500 {"status":500,"erro":"ERRO_INTERNO","mensagem":"Não foi possível processar a solicitação. Nenhuma alteração foi realizada."}
[FI-01a] agendamentos no banco após a falha: 0
[FI-01a] nova tentativa, sem falha: 201
[FI-01b] INSERT executado com id [2] e falha logo em seguida: HTTP 500 {...}
[FI-01b] agendamentos no banco após o rollback: 0
```
No FI-01b, o registro de id 2 chegou a ser inserido, mas a transação foi desfeita e ele não existe no banco depois da falha. A resposta não expõe a mensagem interna da exceção ("conexão com o banco perdida"), que fica só no log do servidor.

**6. Análise e melhorias.** A garantia da RN07 se manteve nos dois momentos de falha, porque validação e gravação estão na mesma transação (`@Transactional`). Pontos a melhorar:
- **500 x 503.** Uma queda de banco é uma falha **transitória**, não um erro do servidor. Responder `503 Service Unavailable` com `Retry-After` diria ao cliente que vale tentar de novo. Exceções como `TransientDataAccessException` e `DataAccessResourceFailureException` poderiam ser tratadas à parte no `GlobalExceptionHandler`.
- **Retry automático com backoff** (Spring Retry ou Resilience4j) para falhas transitórias. É seguro aqui porque a transação foi desfeita por completo.
- **Idempotência.** Se a falha acontecer depois do commit (por exemplo, a resposta se perde na rede), a nova tentativa do cliente recebe 409 no próprio horário. Um cabeçalho `Idempotency-Key` permitiria devolver o agendamento já criado.
- **Observabilidade.** Um identificador de correlação no log e na resposta ligaria a reclamação de um cliente ao erro registrado no servidor.

---

## FI-02: falha ao atualizar o status no cancelamento (RF04 / RN05 / RN06)

**1. Funcionalidade e ponto.** `PATCH /appointments/{id}/cancel`. A falha acontece em `AgendamentoService.cancelar()`, na gravação, depois de `agendamento.cancelar(agora)` já ter mudado o objeto em memória.

**2. Falha introduzida.** `DataAccessResourceFailureException` ao gravar o novo status.

**3. Comportamento esperado.**
- Resposta 500.
- No banco, o agendamento continua **CONFIRMADO**, com `cancelado_em` nulo.
- O horário **continua ocupado**: a RN06 não pode ser aplicada pela metade, e outro cliente que tentar o mesmo horário recebe 409.
- Uma nova tentativa de cancelamento funciona.

**4. Teste.** `fi02_falhaAoCancelar`.

**5. Resultado observado.**
```
[FI-02] cancelamento com falha injetada: HTTP 500 {"status":500,"erro":"ERRO_INTERNO",...}
[FI-02] estado no banco após a falha: {status=CONFIRMADO, cancelado_em=null}
[FI-02] nova tentativa de cancelamento, sem falha: 200
```

**6. Análise e melhorias.**
- **Por que a falha foi possível de testar.** Com JPA, alterar um objeto carregado é gravado automaticamente no commit (*dirty checking*), sem chamar `save`. Se o código dependesse só disso, uma falha injetada em `save` nunca aconteceria e o teste passaria sem testar nada. Por isso o service chama `saveAndFlush` explicitamente. Essa decisão foi tomada justamente para tornar o ponto de falha observável e controlável.
- A mensagem "Nenhuma alteração foi realizada" é **verdadeira** neste caso, graças ao rollback, e o cliente não fica achando que cancelou.
- **Melhoria:** as mesmas do FI-01 (503 e retry). Além disso, se a falha ocorrer depois do commit, a nova tentativa do cliente recebe 409 "Agendamento já cancelado". Avaliar se o cancelamento deveria ser **idempotente** (devolver 200 quando já estiver cancelado) é uma decisão de negócio que mexe com a RN05.

---

## FI-03: latência na consulta de disponibilidade (RF05)

**1. Funcionalidade e ponto.** `GET /appointments/availability`. A falha acontece na consulta dos agendamentos confirmados do dia (`confirmadosEntre`), que roda dentro de uma transação somente leitura.

**2. Falha introduzida.** Atraso de **1 segundo** em cada consulta, simulando um banco lento.

**3. Comportamento esperado.**
- A resposta continua **correta** (os horários livres certos), só que mais lenta.
- Para observar a degradação, são feitas mais requisições simultâneas (15) do que o número de conexões no pool (10).

**4. Teste.** `fi03_latenciaNaDisponibilidade`.

**5. Resultado observado.**
```
[FI-03] requisição isolada: HTTP 200 em 1047 ms
[FI-03] 15 requisições simultâneas, pool de 10 conexões: 15 com HTTP 200, mais rápida 1047 ms, mais lenta 2177 ms
```

**6. Análise e melhorias.** A aplicação **não tem nenhum limite de tempo**, então a lentidão do banco passa direto para o cliente. E há um efeito em cascata: cada requisição segura uma conexão durante toda a transação. Com 15 requisições e 10 conexões, 5 clientes esperaram uma rodada inteira e **um atraso de 1 s virou 2,2 s**. Com mais carga, as requisições ficariam até 30 s esperando uma conexão (o `connectionTimeout` padrão do Hikari) antes de falhar. Esse comportamento é investigado no Desafio 3. Melhorias:
- **Timeout de consulta** (`jakarta.persistence.query.timeout`) ou `@Transactional(timeout = ...)`, para falhar rápido em vez de prender a conexão.
- **`connectionTimeout` do Hikari menor** (por exemplo, 2 a 5 s), para que, com o pool esgotado, a resposta seja um erro rápido e não uma espera longa.
- **Cache da disponibilidade por dia e serviço**, invalidado ao criar ou cancelar um agendamento. É uma consulta muito lida e pouco alterada.
- **Circuit breaker** (Resilience4j), para parar de mandar consultas a um banco que já está lento.

---

## FI-04: condição de corrida na verificação de conflito (RN04)

**1. Funcionalidade e ponto.** `POST /appointments`, entre a verificação `existeConflito(...)` e a gravação `saveAndFlush(...)`.

**2. Falha introduzida.** Depois da consulta real de conflito, a resposta é atrasada em 300 ms. Isso alarga a janela entre "verifiquei que está livre" e "gravei", tornando reproduzível uma condição de corrida que, sem a injeção, dependeria da sorte. Então **20 clientes** pedem o mesmo horário ao mesmo tempo.
- **FI-04a:** com a exclusion constraint do PostgreSQL (configuração normal).
- **FI-04b:** com a constraint removida durante o teste e recriada ao final.

**3. Comportamento esperado.** Exatamente **1** agendamento gravado e 19 respostas 409. No FI-04b, espera-se que o defeito apareça.

**4. Teste.** `fi04a_concorrenciaComConstraint` e `fi04b_concorrenciaSemConstraint`.

**5. Resultado observado.**
```
[FI-04a] COM constraint -> respostas {201=1, 409=19}, agendamentos gravados: 1
[FI-04b] SEM constraint -> respostas {201=10, 409=10}, agendamentos gravados: 10
```

**6. Análise e melhorias.**
- **A verificação feita só na aplicação não basta.** Sem a constraint, **10 clientes receberam confirmação para o mesmo horário**. É o defeito clássico de "verificar e depois agir" (*check-then-act*): todos verificam antes de qualquer um gravar.
- **O número 10 não é coincidência: é o tamanho do pool de conexões.** Os 10 primeiros pegaram uma conexão e passaram juntos pela verificação. Os outros 10 esperaram uma conexão livre e, quando conseguiram, os registros já existiam, por isso receberam 409. O pool estava limitando o estrago **por acaso**. Com um pool maior, haveria mais duplicatas.
- **Com a constraint, a regra vale mesmo sob concorrência.** O PostgreSQL faz o segundo INSERT esperar o primeiro terminar e então o recusa (SQLSTATE `23P01`). A aplicação converte esse erro no mesmo 409 `HORARIO_INDISPONIVEL`, então o cliente não percebe diferença.
- **Por que não lock pessimista.** `SELECT ... FOR UPDATE` trava as linhas encontradas, mas quando o horário está livre **não há linha para travar**, e o problema continuaria.
- **Alternativas:**
  - isolamento `SERIALIZABLE`: funciona, mas exige tratar o erro `40001` com nova tentativa;
  - *advisory lock* por dia (`pg_advisory_xact_lock`): serializa os agendamentos do mesmo dia.

  A exclusion constraint foi escolhida por ser **declarativa**: o banco garante a regra mesmo que outro sistema ou um script grave direto na tabela.
- **A verificação na aplicação foi mantida.** Ela resolve o caso comum com uma mensagem clara e sem gerar erro no banco. A constraint fica como garantia final.

---

## Limitações desta abordagem

- As falhas são simuladas na fronteira do repositório (exceções do Spring Data). Isso reproduz o efeito de um erro de banco, mas não uma falha real de rede ou do servidor PostgreSQL. Uma evolução seria usar **Toxiproxy** (com Testcontainers) entre a aplicação e o banco, para injetar latência, perda de pacotes e quedas de conexão em nível de infraestrutura.
- O atraso usado no FI-04 (300 ms) torna a corrida reproduzível. Em produção, a janela é bem menor, mas existe, e com carga suficiente acontece.

## Como executar

Pré-requisitos: JDK 17 ou superior e Docker em execução.

```bash
./mvnw test -Dtest=FaultInjectionTest
```

As observações de cada cenário são gravadas em `target/fault-injection/evidencias.txt`.

## Evidências

Uma cópia da execução de 08/12/2026 está em [`docs/evidencias/fault-injection/`](evidencias/fault-injection/):

- [`evidencias.txt`](evidencias/fault-injection/evidencias.txt): o que cada cenário observou (respostas HTTP e estado do banco);
- [`resultado-junit.txt`](evidencias/fault-injection/resultado-junit.txt): resultado do JUnit (6 testes, 0 falhas).
