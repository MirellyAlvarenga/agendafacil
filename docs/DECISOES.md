# Decisões de projeto - AgendaFácil

Registro das decisões técnicas e de regra de negócio. Serve de base para o README e para a análise dos desafios.

## Decisões gerais

| Tema | Decisão |
|---|---|
| Agenda | Uma única agenda (sem vários profissionais). Dois agendamentos conflitam se os horários se sobrepõem, mesmo sendo de serviços diferentes. |
| Fuso | `America/Sao_Paulo`. Datas no formato `2026-12-15T10:00`, gravadas como `TIMESTAMP` sem fuso (horário local). |
| Status | `CONFIRMADO` ou `CANCELADO`. Cancelamento não apaga o registro (histórico). |
| Hora atual | Sempre via bean `Clock` (`ClockConfig`). Nos testes, é substituído por `Clock.fixed(...)`. |
| Schema | Criado só pelo Flyway (`db/migration`). O Hibernate roda com `ddl-auto=validate`. |
| Erros | Corpo único: `{ "status", "erro", "mensagem" }`, mais `"campos"` em erros de validação. Falhas inesperadas viram 500 `ERRO_INTERNO`, sem stack trace nem SQL. |
| Versão do banco | `postgres:17-alpine` no `docker-compose.yml` e no Testcontainers. |

## Regras de negócio

| Regra | Comportamento | Resposta |
|---|---|---|
| RN01 | `clienteNome` obrigatório, mínimo de 2 caracteres. `clienteContato` deve ser um e-mail válido **ou** um telefone: remove-se tudo que não é dígito e o resultado precisa ter 10 ou 11 dígitos (`(31) 99999-9999` é aceito). | 400 `VALIDACAO`, com `campos` |
| RN02 | `serviceId` precisa existir. | 404 `SERVICO_NAO_ENCONTRADO` |
| RN03 | `dataHora` precisa ser posterior ao momento atual. | 400 `DATA_PASSADA` |
| RN04 | Fim = início + duração. Há conflito com um CONFIRMADO quando `novoInicio < existenteFim` e `novoFim > existenteInicio` (intervalo `[início, fim)`). Cancelados não contam. | 409 `HORARIO_INDISPONIVEL` |
| RN05 | Cancelar só se existir e estiver CONFIRMADO. | 404 `AGENDAMENTO_NAO_ENCONTRADO` / 409 `AGENDAMENTO_JA_CANCELADO` |
| RN06 | Cancelar libera o horário (consequência da RN04 considerar só CONFIRMADO). | - |
| RN07 | Validações e gravação em uma transação (`@Transactional`) no service, com `saveAndFlush`. Qualquer falha desfaz tudo. | 500 `ERRO_INTERNO` em falha inesperada |
| RN08 | Segunda a sábado, das 08h00 às 18h00. O serviço precisa **terminar** até as 18h00. | 400 `FORA_DO_EXPEDIENTE` |
| RN09 | Início em múltiplos de 30 minutos (08h00, 08h30...). | 400 `HORARIO_FORA_DO_SLOT` |

### Ordem das validações no `POST /appointments`

1. RN01, pelo Bean Validation no controller. Todos os campos inválidos voltam juntos em `campos`.
2. RN02: o serviço existe?
3. RN03: a data é futura?
4. RN09: o início está em um slot de 30 minutos?
5. RN08: o serviço cabe no expediente? Depende da duração do serviço, por isso vem depois da RN02.
6. RN04: há conflito com algum agendamento CONFIRMADO?
7. Gravação com `saveAndFlush` (RN07). Se a exclusion constraint barrar a gravação (`23P01`), a resposta também é 409.

O primeiro erro de regra encontrado interrompe a verificação. Nome e contato são gravados sem espaços nas pontas.

### Outras decisões de implementação

- **Cancelamento de agendamento que já passou:** é permitido. A RN05 só exige que o agendamento exista e esteja CONFIRMADO.
- **Formato das datas nas respostas:** `dataHora` e `dataHoraFim` saem como `2026-12-15T10:00`, igual ao formato de entrada. `criadoEm` e `canceladoEm` incluem os segundos.
- **Filtro `?data=` do RF03:** considera os agendamentos que **começam** naquele dia.
- **Testes:** o relógio fica fixo em segunda-feira, 14/12/2026, 09:10 (`ClockFixo`), para que os resultados não mudem com a data em que os testes rodam.

### Disponibilidade (RF05) - `GET /appointments/availability?data=&serviceId=`

| Situação | Resposta |
|---|---|
| Data passada | 400 `DATA_PASSADA` |
| Domingo | 200 com lista vazia |
| Dia de hoje | Só os horários posteriores ao momento atual (RN03) |
| `serviceId` inexistente | 404 `SERVICO_NAO_ENCONTRADO` |

## Concorrência na RN04

**Problema.** Dois pedidos simultâneos para o mesmo horário podem passar pela verificação de conflito antes de qualquer um gravar. Nesse caso, os dois são salvos.

**Por que lock pessimista não resolve.** `SELECT ... FOR UPDATE` trava apenas as linhas que existem. Se o horário está livre, a consulta não retorna nenhuma linha e nada fica travado, então os dois pedidos continuam passando.

**Solução adotada.** Exclusion constraint no PostgreSQL (`V1__schema.sql`):

```sql
EXCLUDE USING gist (tsrange(data_hora, data_hora_fim, '[)') WITH &&)
    WHERE (status = 'CONFIRMADO')
```

O banco garante a regra mesmo que a aplicação falhe. A violação gera SQLSTATE `23P01`, que o `GlobalExceptionHandler` converte em 409 `HORARIO_INDISPONIVEL`.

**Como será demonstrado.** Teste JUnit dedicado em que 20 threads fazem `POST` no mesmo horário, sincronizadas por `CountDownLatch`:

- sem a constraint (removida no teste): mais de um registro gravado, o que demonstra o defeito;
- com a constraint: exatamente 1 gravado e 19 respostas 409.

Resultado obtido: **10 gravados sem a constraint** (o mesmo número de conexões do pool) e **1 gravado com a constraint**. Detalhes no cenário FI-04 de [FAULT_INJECTION.md](FAULT_INJECTION.md).

Os experimentos de desempenho usam `GET /appointments/availability`, que só lê dados e por isso não expõe a condição de corrida. Um script k6 extra só com `POST` pode complementar a demonstração.

## Fault Injection e JPA

Mudar o status de uma entidade carregada só seria gravado no commit, por dirty checking, sem chamar `save`. Por isso, o agendamento e o cancelamento chamam `repository.saveAndFlush(...)` explicitamente:

1. a falha injetada no repositório (`@MockitoSpyBean`) acontece de fato no ponto testado;
2. a violação da exclusion constraint aparece ainda dentro do service, e não só no commit.
