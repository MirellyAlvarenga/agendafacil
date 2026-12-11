# AgendaFácil

API REST de agendamento de horários para um salão de beleza / barbearia, desenvolvida como trabalho final da disciplina de **Teste de Software** (PUC Minas).

O objetivo do trabalho não é só a API. Sobre ela foram aplicadas três técnicas de teste:

| Desafio | Técnica | Documentação | Resultado |
|---|---|---|---|
| 1 | BDD (Cucumber, Dado/Quando/Então) | [docs/BDD.md](docs/BDD.md) | 22 cenários automatizados, todos passando |
| 2 | Fault Injection | [docs/FAULT_INJECTION.md](docs/FAULT_INJECTION.md) | 4 pontos de falha (6 testes), sem dados inconsistentes |
| 3 | Teste de desempenho (k6) | [docs/DESEMPENHO.md](docs/DESEMPENHO.md) | Experimentos A (10 VUs) e B (30 VUs), análise e 7 propostas de melhoria |

As regras de negócio e as decisões técnicas estão em [docs/DECISOES.md](docs/DECISOES.md).

## Integrantes

| # | Nome |
|---|---|
| 1 | Mirelly Pego Cordeiro de Alvarenga |
| 2 | Rafael de Faria Neves Alves Franco |
| 3 | Igor Emanuel Andrade Reis |
| 4 | Matheus Gaston Viana Silveira |
| 5 | Paulo Henrique Fonseca de Assis |
| 6 | João Gabriel Santos |

---

## Sumário

- [Tecnologias](#tecnologias)
- [Pré-requisitos](#pré-requisitos)
- [Configuração](#configuração)
- [Como executar a aplicação](#como-executar-a-aplicação)
- [Endpoints](#endpoints)
- [Regras de negócio](#regras-de-negócio)
- [Como executar os testes](#como-executar-os-testes)
- [Desafio 1: BDD](#desafio-1-bdd)
- [Desafio 2: Fault Injection](#desafio-2-fault-injection)
- [Desafio 3: Teste de desempenho](#desafio-3-teste-de-desempenho)
- [Estrutura do repositório](#estrutura-do-repositório)
- [Evidências](#evidências)
- [Problemas comuns](#problemas-comuns)

---

## Tecnologias

| Camada | Tecnologia |
|---|---|
| Linguagem | Java 17 |
| Framework | Spring Boot 4.2 (Web MVC, Data JPA, Validation) |
| Banco de dados | PostgreSQL 17, com migrações Flyway |
| Documentação da API | springdoc-openapi (Swagger UI) |
| Testes unitários | JUnit 5 + Mockito + AssertJ |
| Testes de integração | Spring Boot Test + Testcontainers (PostgreSQL real) |
| BDD | Cucumber 8 (Gherkin em português) |
| Fault Injection | `@MockitoSpyBean` no repositório + `JdbcTemplate` para conferir o banco |
| Desempenho | k6 2.4 (executado via Docker) |
| Build | Maven (wrapper `./mvnw` incluído) |
| Infraestrutura | Docker e Docker Compose |

## Pré-requisitos

| Ferramenta | Para quê | Versão |
|---|---|---|
| **Docker** (Docker Desktop no Windows/macOS) | Subir a aplicação e o banco; os testes usam Testcontainers; o k6 roda em container | 24 ou superior, **em execução** |
| **JDK** | Compilar e rodar os testes | 17 ou superior (`JAVA_HOME` apontando para ele) |
| **Git Bash** (só no Windows) | Rodar o script dos experimentos de desempenho | Vem com o Git for Windows |

Não é preciso instalar Maven, PostgreSQL nem k6: o Maven vem pelo wrapper `./mvnw` e os outros dois rodam em containers.

```bash
git clone https://github.com/MirellyAlvarenga/agendafacil.git
cd agendafacil
```

## Configuração

Não é preciso configurar nada para rodar: os valores padrão já funcionam com o `docker-compose.yml`. As configurações ficam em [src/main/resources/application.properties](src/main/resources/application.properties) e podem ser trocadas por variáveis de ambiente.

| Propriedade | Variável de ambiente | Padrão | Para quê |
|---|---|---|---|
| `spring.datasource.url` | `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5432/agendafacil` | Endereço do banco. No container da aplicação, o compose aponta para `postgres:5432` |
| `spring.datasource.username` | `SPRING_DATASOURCE_USERNAME` | `agendafacil` | Usuário do banco |
| `spring.datasource.password` | `SPRING_DATASOURCE_PASSWORD` | `agendafacil` | Senha do banco |
| `app.zone` | `APP_ZONE` | `America/Sao_Paulo` | Fuso em que as datas da API são interpretadas e em que a "hora atual" é calculada |
| `server.port` | `SERVER_PORT` | `8080` | Porta da API |

Outras decisões fixas na configuração:

- **O schema é criado só pelo Flyway** ([src/main/resources/db/migration/](src/main/resources/db/migration/)). O Hibernate apenas valida (`ddl-auto=validate`), porque a *exclusion constraint* da RN04 não pode ser gerada por ele.
- **Recursos do container da aplicação** limitados a 2 CPUs e 1 GB no `docker-compose.yml`, para que os experimentos de desempenho rodem em condições equivalentes em qualquer máquina.
- **Credenciais** `agendafacil`/`agendafacil` são só para ambiente local e de teste.

## Como executar a aplicação

### Opção 1: tudo com Docker Compose (recomendado)

Sobe o PostgreSQL e a aplicação, sem precisar de JDK:

```bash
docker compose up -d --build
```

| Serviço | Endereço |
|---|---|
| API | http://localhost:8080 |
| Swagger UI | http://localhost:8080/swagger-ui.html |
| Especificação OpenAPI | http://localhost:8080/v3/api-docs |
| PostgreSQL | `localhost:5432`, banco/usuário/senha `agendafacil` |

O Flyway cria as tabelas e cadastra os 4 serviços na primeira inicialização. Para parar:

```bash
docker compose down        # mantém os dados
docker compose down -v     # apaga também o volume do banco
```

### Opção 2: aplicação local, banco no Docker

Útil durante o desenvolvimento:

```bash
docker compose up -d postgres
./mvnw spring-boot:run
```

### Opção 3: aplicação local com banco descartável

Sobe um PostgreSQL temporário via Testcontainers, sem usar o `docker-compose.yml`. O banco é apagado quando a aplicação termina.

```bash
./mvnw spring-boot:test-run
```

> No Windows (PowerShell ou cmd), use `mvnw.cmd` no lugar de `./mvnw`.

## Endpoints

Foram implementados os **5 requisitos funcionais** do catálogo do enunciado, com os endpoints sugeridos. RF01, RF02, RF04 e RF05 têm cenários BDD; RF02, RF04 e RF05 são usados no Fault Injection; RF05 é o endpoint do teste de desempenho. O RF03 é coberto pelos testes unitários e de integração.

| RF | Método | Caminho | Descrição | Respostas |
|---|---|---|---|---|
| RF01 | `GET` | `/services` | Lista os serviços oferecidos | 200 |
| RF02 | `POST` | `/appointments` | Cria um agendamento | 201, 400, 404, 409 |
| RF03 | `GET` | `/appointments?data=&status=` | Lista agendamentos, com filtros opcionais por dia e status | 200, 400 |
| RF03 | `GET` | `/appointments/{id}` | Consulta um agendamento | 200, 404 |
| RF04 | `PATCH` | `/appointments/{id}/cancel` | Cancela um agendamento | 200, 404, 409 |
| RF05 | `GET` | `/appointments/availability?data=&serviceId=` | Horários livres de um serviço em um dia | 200, 400, 404 |

### Serviços cadastrados

| id | Serviço | Duração | Preço |
|---|---|---|---|
| 1 | Corte | 30 min | R$ 40,00 |
| 2 | Barba | 30 min | R$ 30,00 |
| 3 | Corte + Barba | 60 min | R$ 65,00 |
| 4 | Coloração | 90 min | R$ 120,00 |

### Exemplos

Os exemplos usam `curl`; os mesmos pedidos podem ser feitos pelo Swagger UI. Ajuste as datas para um dia futuro de segunda a sábado.

**Criar um agendamento (RF02)**

```bash
curl -i -X POST http://localhost:8080/appointments \
  -H "Content-Type: application/json" \
  -d '{"clienteNome":"Ana Souza","clienteContato":"(31) 99999-9999","serviceId":1,"dataHora":"2026-12-15T10:00"}'
```

```http
HTTP/1.1 201
Location: http://localhost:8080/appointments/1

{"id":1,"clienteNome":"Ana Souza","clienteContato":"(31) 99999-9999","serviceId":1,"servicoNome":"Corte",
 "dataHora":"2026-12-15T10:00","dataHoraFim":"2026-12-15T10:30","status":"CONFIRMADO",
 "criadoEm":"2026-12-08T21:29:18","canceladoEm":null}
```

**Conflito de horário (RN04):** um "Corte + Barba" (60 min) às 09:30 se sobrepõe ao corte das 10:00.

```bash
curl -X POST http://localhost:8080/appointments \
  -H "Content-Type: application/json" \
  -d '{"clienteNome":"Bruno","clienteContato":"bruno@email.com","serviceId":3,"dataHora":"2026-12-15T09:30"}'
```

```json
{"status":409,"erro":"HORARIO_INDISPONIVEL","mensagem":"O horário solicitado não está disponível"}
```

**Horários disponíveis (RF05):** o horário das 10:00 não aparece.

```bash
curl "http://localhost:8080/appointments/availability?data=2026-12-15&serviceId=1"
```

```json
{"data":"2026-12-15","serviceId":1,"servicoNome":"Corte","duracaoMinutos":30,
 "horariosDisponiveis":["2026-12-15T08:00","2026-12-15T08:30","2026-12-15T09:00","2026-12-15T09:30",
                        "2026-12-15T10:30", "...", "2026-12-15T17:30"]}
```

**Cancelar (RF04) e listar (RF03)**

```bash
curl -X PATCH http://localhost:8080/appointments/1/cancel
curl "http://localhost:8080/appointments?data=2026-12-15&status=CONFIRMADO"
```

### Formato dos erros

Todos os erros têm o mesmo corpo. Em erros de validação, `campos` traz os problemas de cada campo:

```json
{
  "status": 400,
  "erro": "VALIDACAO",
  "mensagem": "Um ou mais campos são inválidos",
  "campos": [
    {"campo": "clienteContato", "mensagem": "deve ser um e-mail válido ou um telefone com 10 ou 11 dígitos"},
    {"campo": "clienteNome", "mensagem": "deve ter entre 2 e 100 caracteres; é obrigatório"}
  ]
}
```

Falhas inesperadas viram `500 ERRO_INTERNO`, sem stack trace nem SQL na resposta.

## Regras de negócio

| Regra | Resumo | Erro |
|---|---|---|
| RN01 | Nome obrigatório (mín. 2 caracteres); contato deve ser e-mail ou telefone com 10/11 dígitos | 400 `VALIDACAO` |
| RN02 | O serviço precisa existir | 404 `SERVICO_NAO_ENCONTRADO` |
| RN03 | Não é possível agendar no passado | 400 `DATA_PASSADA` |
| RN04 | Não pode haver sobreposição com um agendamento CONFIRMADO (garantido também por uma *exclusion constraint* no banco) | 409 `HORARIO_INDISPONIVEL` |
| RN05 | Só se cancela um agendamento existente e CONFIRMADO | 404 / 409 `AGENDAMENTO_JA_CANCELADO` |
| RN06 | Cancelar libera o horário | - |
| RN07 | Validação e gravação na mesma transação: uma falha desfaz tudo | 500 `ERRO_INTERNO` |
| RN08 | Segunda a sábado, das 08h às 18h; o serviço precisa terminar até as 18h | 400 `FORA_DO_EXPEDIENTE` |
| RN09 | Início em múltiplos de 30 minutos | 400 `HORARIO_FORA_DO_SLOT` |

Detalhes, ordem das validações e a solução para a condição de corrida da RN04 estão em [docs/DECISOES.md](docs/DECISOES.md).

## Como executar os testes

Os testes de integração, BDD e Fault Injection sobem um PostgreSQL real com Testcontainers, então **o Docker precisa estar em execução**. Não é preciso subir o `docker-compose`.

```bash
./mvnw test                                  # todos os testes (≈ 2 min)
./mvnw test -Dtest=CucumberTest              # Desafio 1: BDD
./mvnw test -Dtest=FaultInjectionTest        # Desafio 2: Fault Injection
./mvnw test -Dtest='*ServiceTest,*Validator*' # exemplo: só alguns unitários
```

| Suíte | Tipo | Testes |
|---|---|---|
| `AgendamentoServiceTest` | Unitário (Mockito, relógio fixo) | 28 |
| `ContatoValidatorTest` | Unitário | 19 |
| `HorarioFuncionamentoTest` | Unitário | 17 |
| `AgendamentoTest` | Unitário (entidade) | 8 |
| `CriarAgendamentoRequestTest` | Unitário (Bean Validation) | 5 |
| `GlobalExceptionHandlerTest` | Unitário (MockMvc) | 6 |
| `AgendamentoApiIntegrationTest` | Integração (API + banco real) | 14 |
| `InfraestruturaBancoTest` | Integração (schema, migrações, constraint) | 5 |
| `AgendafacilApplicationTests` | Integração (contexto sobe) | 1 |
| `CucumberTest` | BDD (Desafio 1) | 22 |
| `FaultInjectionTest` | Fault Injection (Desafio 2) | 6 |
| **Total** | | **131** |

Última execução completa: 08/12/2026, 131 testes, 0 falhas.

Os testes não dependem da data em que rodam: a hora atual vem de um bean `Clock`, fixado em segunda-feira, 14/12/2026, 09:10.

## Desafio 1: BDD

Cenários escritos em Gherkin, em português, em [src/test/resources/features/](src/test/resources/features/), e executados contra a API real via HTTP.

| Arquivo | Cobre |
|---|---|
| `01_servicos.feature` | RF01 |
| `02_agendamento.feature` | RF02, RN01 a RN04, RN07 a RN09 |
| `03_cancelamento.feature` | RF04, RN05, RN06 |
| `04_disponibilidade.feature` | RF05, RN03, RN08 |

São 13 cenários e 2 esquemas de cenário (22 execuções), marcados com as tags `@sucesso`, `@falha` e `@regra-de-negocio`, além da regra coberta (`@RN04`, por exemplo). Além do status HTTP, os passos conferem o que ficou gravado no banco.

```bash
./mvnw test -Dtest=CucumberTest -Dcucumber.filter.tags="@regra-de-negocio"
```

Relatório HTML em `target/cucumber-reports/cucumber.html`. Detalhes em [docs/BDD.md](docs/BDD.md).

## Desafio 2: Fault Injection

As falhas são injetadas no repositório com `@MockitoSpyBean`, com a aplicação completa rodando. Cada cenário confere a resposta HTTP **e** o estado do banco.

| Cenário | Ponto de falha | Falha injetada | Resultado |
|---|---|---|---|
| FI-01 | Gravação do agendamento | Exceção antes e depois do `INSERT` | 500 sem detalhes internos, nada gravado (rollback) |
| FI-02 | Gravação do cancelamento | Exceção ao salvar o novo status | 500, agendamento continua CONFIRMADO |
| FI-03 | Consulta de disponibilidade | Atraso de 1 s em 15 pedidos simultâneos | Respostas corretas; o pool de 10 conexões vira fila (≈ 2,2 s) |
| FI-04 | Verificação de conflito (RN04) | Atraso de 300 ms com 20 pedidos simultâneos | Com a constraint, 1 gravado e 19 × 409; sem ela, **10 duplicados** |

O FI-04 mostra por que a verificação só na aplicação não basta e justifica a *exclusion constraint* no PostgreSQL. Análise e propostas de melhoria em [docs/FAULT_INJECTION.md](docs/FAULT_INJECTION.md).

## Desafio 3: Teste de desempenho

Endpoint testado: `GET /appointments/availability`, o mais pesado da API (lê o serviço, os agendamentos do dia e calcula os horários livres). O banco é populado com cerca de 2 mil agendamentos em 103 dias.

| Experimento | VUs | RPS | Tempo médio | p95 | Erros |
|---|---|---|---|---|---|
| A | 10 | 657 | 14,6 ms | 39 ms | 0% |
| B | 30 | 620 | 47,5 ms | 105 ms | 0% |

Médias de duas execuções de 1 minuto de cada experimento, depois de 5 minutos de aquecimento da JVM. Triplicar os usuários **não aumentou a vazão, só a espera**: a aplicação já está no limite de CPU com 10 VUs. A análise completa, o gargalo, uma consulta que varre todo o histórico (≈ 70 vezes mais lenta que o necessário) e as propostas de melhoria estão em [docs/DESEMPENHO.md](docs/DESEMPENHO.md).

### Executar os experimentos

Com o Docker em execução, no **Git Bash** (Windows) ou em um terminal Linux/macOS:

```bash
./k6/executar-experimentos.sh
```

O script recria os containers, popula o banco, aquece a aplicação e roda A, B e as repetições (≈ 11 minutos). Os resultados ficam em [k6/resultados/](k6/resultados/). Para rodar um experimento avulso, veja [k6/README.md](k6/README.md).

## Estrutura do repositório

```text
agendafacil/
├── src/main/java/br/pucminas/agendafacil/
│   ├── agendamento/          # entidade, regras (service), controller, DTOs, horário de funcionamento
│   ├── servico/              # catálogo de serviços (RF01)
│   ├── exception/            # erros da API e tratamento global
│   ├── validation/           # validação de e-mail/telefone (RN01)
│   └── config/               # Clock (hora atual injetável)
├── src/main/resources/
│   ├── application.properties
│   └── db/migration/         # Flyway: schema e serviços iniciais
├── src/test/java/br/pucminas/agendafacil/
│   ├── agendamento/ ...      # testes unitários e de integração
│   ├── bdd/                  # passos do Cucumber (Desafio 1)
│   └── faultinjection/       # cenários de Fault Injection (Desafio 2)
├── src/test/resources/features/   # cenários Gherkin (Desafio 1)
├── k6/                       # scripts, massa de dados e resultados (Desafio 3)
├── docs/
│   ├── DECISOES.md           # regras de negócio e decisões técnicas
│   ├── BDD.md                # Desafio 1
│   ├── FAULT_INJECTION.md    # Desafio 2
│   ├── DESEMPENHO.md         # Desafio 3
│   └── evidencias/           # cópias dos relatórios de execução
├── docker-compose.yml
├── Dockerfile
└── pom.xml
```

## Evidências

| Desafio | Evidência |
|---|---|
| 1. BDD | [docs/evidencias/bdd/cucumber.html](docs/evidencias/bdd/cucumber.html) (relatório visual) e [cucumber.txt](docs/evidencias/bdd/cucumber.txt): 22 cenários, todos ✔ |
| 2. Fault Injection | [docs/evidencias/fault-injection/evidencias.txt](docs/evidencias/fault-injection/evidencias.txt) (respostas e estado do banco em cada cenário) e [resultado-junit.txt](docs/evidencias/fault-injection/resultado-junit.txt) |
| 3. Desempenho | [k6/resultados/](k6/resultados/): métricas, saída completa do k6 e uso de CPU/memória de cada experimento, além das rodadas descartadas e da investigação do gargalo |

Ao rodar os testes de novo, os relatórios são gerados em `target/cucumber-reports/` e `target/fault-injection/`.

## Problemas comuns

| Sintoma | Causa provável | Solução |
|---|---|---|
| `Could not find a valid Docker environment` | Docker parado | Abrir o Docker Desktop e esperar ficar "running" |
| `class, interface, enum, or record expected` | `JAVA_HOME` aponta para um JDK antigo (8 ou 11) | Apontar `JAVA_HOME` para o JDK 17+ e abrir um terminal novo |
| `Port 5432 is already in use` | Outro PostgreSQL rodando na máquina | Parar o outro serviço ou mudar a porta no `docker-compose.yml` |
| `./k6/executar-experimentos.sh: bad interpreter` | Script com quebra de linha CRLF | Clonar de novo (o `.gitattributes` força LF) ou rodar `sed -i 's/\r$//' k6/executar-experimentos.sh` |
| Script do k6 não roda no PowerShell | É um script Bash | Usar o Git Bash |
