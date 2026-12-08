# Desafio 1 - BDD: especificação e automação de cenários

Os cenários foram escritos em Gherkin, em português (`# language: pt`), e automatizados com **Cucumber 8 + JUnit 5 + Spring Boot**.

## Como os testes funcionam

- **API real, via HTTP.** Cada execução sobe a aplicação inteira em uma porta aleatória. Os passos fazem requisições HTTP de verdade, como um cliente faria pelo Postman.
- **Banco real.** Um PostgreSQL 17 é criado pelo Testcontainers, com as mesmas migrações Flyway da aplicação, inclusive a exclusion constraint da RN04.
- **Tempo controlado.** O passo `Dado que o momento atual é "..."` ajusta o relógio da aplicação (`RelogioControlado`). Assim, regras que dependem da hora atual (RN03 e RF05) sempre dão o mesmo resultado, não importa o dia em que os testes rodem.
- **Cenários isolados.** Antes de cada cenário, os agendamentos são apagados e o relógio volta ao padrão: segunda-feira, 14/12/2026, 09:10.
- **Verificação da consistência dos dados.** Além da resposta HTTP, alguns passos conferem o que ficou gravado no banco. Exemplo: `nenhum agendamento deve ter sido gravado`.

## Cenários implementados

São 13 cenários e 2 esquemas de cenário, totalizando **22 execuções** (cada linha de `Exemplos` conta como uma).

| # | Cenário | Tipo | Requisitos |
|---|---|---|---|
| 1 | Listar os serviços cadastrados | Sucesso | RF01 |
| 2 | Agendamento realizado com sucesso | **Sucesso** | RF02 |
| 3 | Impedir agendamento em horário ocupado | **Regra de negócio** | RF02, RN04 |
| 4 | Conflito de horário considera a duração dos serviços (5 exemplos) | **Regra de negócio** | RF02, RN04 |
| 5 | Rejeitar agendamento em data passada | **Falha** | RF02, RN03 |
| 6 | Rejeitar agendamento fora do expediente ou fora dos intervalos de 30 minutos (4 exemplos) | **Falha** | RF02, RN08, RN09 |
| 7 | Rejeitar agendamento com dados do cliente inválidos | **Falha** | RF02, RN01 |
| 8 | Rejeitar agendamento de serviço não cadastrado | **Falha** | RF02, RN02 |
| 9 | Cancelar agendamento libera o horário | **Regra de negócio** | RF04, RN05, RN06 |
| 10 | Não permitir cancelar um agendamento já cancelado | **Falha** | RF04, RN05 |
| 11 | Não permitir cancelar um agendamento inexistente | **Falha** | RF04, RN05 |
| 12 | Horários ocupados não aparecem, considerando a duração do serviço | **Regra de negócio** | RF05, RN04 |
| 13 | No dia atual, só aparecem horários futuros | Regra de negócio | RF05, RN03 |
| 14 | Domingo não tem horários disponíveis | Regra de negócio | RF05, RN08 |
| 15 | Não consultar disponibilidade de data passada | **Falha** | RF05, RN03 |

Os cenários estão marcados com tags (`@sucesso`, `@falha`, `@regra-de-negocio`, `@RF02`, `@RN04`...), que permitem rodar só um grupo.

### Exemplos

```gherkin
Cenário: Agendamento realizado com sucesso
  Dado que existe o serviço "Corte" com duração de 30 minutos
  E que o horário "2026-12-15T10:00" está disponível para o serviço "Corte"
  Quando o cliente "Ana Souza" solicita um agendamento do serviço "Corte" para "2026-12-15T10:00"
  Então o sistema deve confirmar o agendamento
  E o agendamento deve terminar em "2026-12-15T10:30"
  E o horário "2026-12-15T10:00" não deve estar mais disponível para o serviço "Corte"
```

```gherkin
Cenário: Impedir agendamento em horário ocupado
  Dado que existe um agendamento confirmado do serviço "Corte" para "2026-12-15T10:00"
  Quando o cliente "Bruno Lima" solicita um agendamento do serviço "Corte" para "2026-12-15T10:00"
  Então o sistema deve rejeitar a solicitação com status 409 e erro "HORARIO_INDISPONIVEL"
  E a mensagem deve ser "O horário solicitado não está disponível"
  E deve existir apenas 1 agendamento gravado
```

```gherkin
Cenário: Cancelar agendamento libera o horário
  Dado que existe um agendamento confirmado do serviço "Corte" para "2026-12-15T10:00"
  Quando o cliente solicita o cancelamento desse agendamento
  Então o status do agendamento deve ser "CANCELADO"
  E o horário "2026-12-15T10:00" deve estar disponível para o serviço "Corte"
  E outro cliente deve conseguir agendar o serviço "Corte" para "2026-12-15T10:00"
```

O esquema de conflito (cenário 4) documenta as bordas do intervalo `[início, fim)` a partir de um Corte das 10:00 às 10:30:

| Pedido | Resultado | Motivo |
|---|---|---|
| Barba 10:00 | 409 | mesmo horário, mesmo sendo outro serviço |
| Coloração 09:00 | 409 | vai até 10:30 e invade o Corte |
| Coloração 09:30 | 409 | engloba o Corte inteiro |
| Corte 10:30 | 201 | começa exatamente quando o Corte termina |
| Coloração 08:30 | 201 | termina exatamente quando o Corte começa |

## Como executar

Pré-requisitos: JDK 17 ou superior e Docker em execução.

```bash
# só os cenários BDD
./mvnw test -Dtest=CucumberTest

# só um grupo de cenários, pela tag
./mvnw test -Dtest=CucumberTest -Dcucumber.filter.tags="@regra-de-negocio"

# todos os testes do projeto (unitários, integração e BDD)
./mvnw test
```

Relatórios gerados em `target/cucumber-reports/`:

| Arquivo | Conteúdo |
|---|---|
| `cucumber.html` | Relatório visual (abrir no navegador) |
| `cucumber.txt` | Todos os cenários e passos em texto, com ✔ ou ✘ |
| `cucumber.json` | Formato para outras ferramentas |

## Evidências

Uma cópia da execução de 08/12/2026 está em [`docs/evidencias/bdd/`](evidencias/bdd/):

- [`cucumber.html`](evidencias/bdd/cucumber.html): relatório visual;
- [`cucumber.txt`](evidencias/bdd/cucumber.txt): 22 cenários e 92 passos, todos ✔.

## Código

| Arquivo | Papel |
|---|---|
| [`src/test/resources/features/`](../src/test/resources/features/) | Cenários em Gherkin |
| [`CucumberTest`](../src/test/java/br/pucminas/agendafacil/bdd/CucumberTest.java) | Executor (JUnit Platform Suite) e plugins de relatório |
| [`CucumberSpringConfig`](../src/test/java/br/pucminas/agendafacil/bdd/CucumberSpringConfig.java) | Sobe a aplicação com PostgreSQL via Testcontainers |
| [`AgendamentoSteps`](../src/test/java/br/pucminas/agendafacil/bdd/AgendamentoSteps.java) | Passos de agendamento, cancelamento e verificações de resposta |
| [`ConsultaSteps`](../src/test/java/br/pucminas/agendafacil/bdd/ConsultaSteps.java) | Passos de serviços e disponibilidade |
| [`Hooks`](../src/test/java/br/pucminas/agendafacil/bdd/Hooks.java) | Limpa os dados e reinicia o relógio antes de cada cenário |
| [`RelogioControlado`](../src/test/java/br/pucminas/agendafacil/bdd/RelogioControlado.java) | Relógio ajustável usado no lugar do `Clock` da aplicação |
| [`ApiCliente`](../src/test/java/br/pucminas/agendafacil/bdd/ApiCliente.java) | Cliente HTTP usado pelos passos |
