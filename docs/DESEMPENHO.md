# Desafio 3 - Teste de Desempenho

## Endpoint escolhido

**`GET /appointments/availability?data=AAAA-MM-DD&serviceId=N`** (RF05)

É o endpoint com mais trabalho por requisição: busca o serviço, consulta os agendamentos confirmados do dia e calcula os horários livres, levando em conta a duração do serviço, o expediente e o horário atual. Também é o mais consultado num sistema de agendamento real, porque o cliente olha a agenda várias vezes antes de marcar.

## Ambiente

| Item | Configuração |
|---|---|
| Máquina | Windows 11, 8 núcleos; Docker Desktop com 12 GB |
| Aplicação | Container com **limite de 2 CPUs e 1 GB** (`docker-compose.yml`), Java 17, Spring Boot 4.2 |
| JVM | Por causa do limite de 2 CPUs, a JVM escolheu sozinha o **SerialGC** e 2 threads de compilação JIT |
| Pool de conexões | HikariCP, padrão de **10 conexões** |
| Banco | PostgreSQL 17, sem limite de CPU |
| Massa de dados | 2.060 agendamentos em 103 dias úteis futuros: 1.030 CONFIRMADO e 1.030 CANCELADO, metade dos horários de cada dia ocupada ([`k6/seed.sql`](../k6/seed.sql)) |
| Gerador de carga | k6 2.4.0, em container, **na mesma máquina** |

## Script e modelo de carga

[`k6/disponibilidade.js`](../k6/disponibilidade.js): cada usuário virtual repete, **sem pausa**, uma consulta de disponibilidade para um dia útil aleatório dos próximos 30 dias e um dos 4 serviços. Cada resposta é verificada (status 200 e lista `horariosDisponiveis` presente).

Sem pausa, cada usuário só manda uma nova requisição quando a anterior termina. Assim, o experimento mede **quanto a aplicação consegue atender** e **como o tempo de resposta reage** quando os usuários simultâneos triplicam.

## Metodologia

Os dois experimentos usam o mesmo endpoint, o mesmo script, a mesma massa de dados (o endpoint só lê, então o banco não muda) e os mesmos limites de CPU e memória. Tudo é executado por [`k6/executar-experimentos.sh`](../k6/executar-experimentos.sh):

1. Containers recriados, para começar sempre do zero.
2. Carga da massa de dados.
3. **Aquecimento de 5 minutos** com 20 usuários (descartado).
4. **A**: 10 VUs por 1 min, depois **B**: 30 VUs por 1 min.
5. **Repetições A e B, intercaladas**, para medir a variação do próprio ambiente.

Durante cada experimento, CPU e memória dos containers são registradas a cada ~5 s.

### Por que 5 minutos de aquecimento

A primeira versão do script usava 30 s de aquecimento. O B saiu com **mais** requisições por segundo do que o A, o que não faz sentido se o A já estivesse no limite. Repetindo o A depois do B, o resultado quase dobrou:

| Rodada | Aquecimento | A (RPS / média) | B (RPS / média) | A repetido (RPS / média) |
|---|---|---|---|---|
| 1 | 30 s | 110 / 89 ms | 174 / 171 ms | 206 / 48 ms |
| 2 | 2 min | 238 / 41 ms | 332 / 89 ms | 385 / 25 ms |
| **3 (oficial)** | **5 min** | **609 / 16 ms** | **632 / 47 ms** | **704 / 14 ms** |

**Causa:** com só 2 CPUs, o compilador JIT da JVM disputa CPU com as próprias requisições, e a aplicação leva vários minutos para atingir o desempenho estável. Medições sucessivas com a aplicação já aquecida mostraram estabilização na faixa de 360 a 470 req/s em janelas de 30 s, depois de cerca de 7 minutos de carga. Por isso o aquecimento passou a ser de 5 minutos, e as repetições intercaladas confirmam que a ordem não distorce mais a comparação. As rodadas 1 e 2 estão guardadas em `k6/resultados/rodada-*` como evidência.

> **Lição:** sem aquecimento suficiente, o primeiro experimento sai pior só por ter sido o primeiro, e a comparação A x B mede a JVM aquecendo, não o efeito da carga.

## Resultados (rodada oficial)

| Métrica | **A** (10 VUs) | A-repetição | **B** (30 VUs) | B-repetição |
|---|---|---|---|---|
| Requisições em 1 min | 36.568 | 42.258 | 37.972 | 36.487 |
| **Requisições por segundo (RPS)** | **609,1** | 704,0 | **632,4** | 607,8 |
| **Tempo médio de resposta** | **15,7 ms** | 13,6 ms | **46,6 ms** | 48,4 ms |
| Mediana | 11,2 ms | 9,5 ms | 36,7 ms | 41,7 ms |
| p90 | 33,2 ms | 29,6 ms | 89,7 ms | 91,3 ms |
| **Percentil 95 (p95)** | **42,3 ms** | 36,1 ms | **104,1 ms** | 106,0 ms |
| p99 | 62,4 ms | 54,0 ms | 172,1 ms | 162,6 ms |
| Máximo | 143,3 ms | 107,6 ms | 523,1 ms | 311,1 ms |
| **Taxa de erros** | **0,00%** | 0,00% | **0,00%** | 0,00% |
| Verificações (checks) ok | 100% | 100% | 100% | 100% |

Valores médios das duas execuções de cada experimento:

| | RPS | Tempo médio | p95 | Erros |
|---|---|---|---|---|
| **A (10 VUs)** | 656,6 | 14,6 ms | 39,2 ms | 0% |
| **B (30 VUs)** | 620,1 | 47,5 ms | 105,0 ms | 0% |
| **B em relação ao A** | **−5,6%** | **3,2 vezes** | **2,7 vezes** | sem mudança |

Uso de recursos durante os experimentos ([`k6/resultados/recursos-*.txt`](../k6/resultados/)):

| | Aplicação (limite 200%) | PostgreSQL |
|---|---|---|
| A | 200 a 220% | 180 a 215% |
| B | 207 a 240% | 158 a 230% |

## Comparação e análise

### 1. Triplicar os usuários não aumentou a vazão, só a espera

Com 10 usuários, a aplicação atendeu ~657 req/s. Com 30, atendeu ~620 req/s, praticamente o mesmo (a diferença está dentro da variação de ~15% entre repetições). Já o **tempo médio subiu 3,2 vezes** e o **p95, 2,7 vezes**.

Esse é o comportamento de um sistema **saturado**: ele já trabalha na capacidade máxima com 10 usuários. Os 20 usuários extras não conseguem mais atendimento por segundo, só entram na fila. Os números batem com a **Lei de Little** (usuários = vazão × tempo de resposta):

| | Previsto (usuários ÷ RPS) | Medido |
|---|---|---|
| A | 10 ÷ 656,6 = **15,2 ms** | 14,6 ms |
| B | 30 ÷ 620,1 = **48,4 ms** | 47,5 ms |

Ou seja, quase todo o aumento do tempo de resposta no B é **tempo de fila**, e não trabalho a mais por requisição.

### 2. Onde está o gargalo: CPU da aplicação

A aplicação ficou em ~210% de CPU, no **limite de 2 CPUs**, desde o experimento A. Esse é o recurso que esgotou.

Para confirmar, a aplicação recebeu 4 CPUs (`docker update --cpus 4`, sem reiniciar) e o B foi repetido ([`investigacao/`](../k6/resultados/investigacao/)):

| B (30 VUs) | RPS | Média | p95 |
|---|---|---|---|
| 2 CPUs | 620 | 47,5 ms | 105 ms |
| 4 CPUs | 729 | 39,6 ms | 87 ms |

A vazão subiu, mas só ~18%, e não o dobro. A amostragem de CPU explica: com 4 CPUs, a aplicação usou ~400%, o PostgreSQL ~300 a 380% e o próprio k6 ~190%, **mais de 9 núcleos numa máquina de 8**. O limite passou a ser a máquina inteira, porque gerador de carga, aplicação e banco disputam a mesma CPU. Na configuração oficial (2 + ~2 + ~1,5 núcleos) ainda havia folga na máquina, então o limite medido nos experimentos A e B é de fato a CPU da aplicação.

### 3. Taxa de erros zero, mas sem proteção

Nenhuma requisição falhou, nem com 30 usuários. Isso é positivo, mas também mostra que **a aplicação não tem nenhum limite**: em vez de recusar carga, ela enfileira, e o tempo de resposta cresce. O Desafio 2 (cenário FI-03) mostrou o mesmo: com o banco lento, as requisições esperam por uma conexão até 30 s (o padrão do Hikari) antes de falhar. Com carga bem maior que 30 usuários, o esperado é o tempo de resposta continuar crescendo até estourar esses limites, e então os erros apareceriam de uma vez.

### 4. Limitação encontrada na consulta ao banco

O PostgreSQL usou quase tanta CPU quanto a aplicação, para consultas simples. Ao investigar o plano de execução da consulta de agendamentos do dia, apareceu um problema que **não aparece no teste, mas aparece com o tempo**:

```sql
-- consulta atual (RF05 e também a verificação de conflito da RN04)
WHERE status = 'CONFIRMADO' AND data_hora < :fimDoDia AND data_hora_fim > :inicioDoDia
```

A condição `data_hora < fimDoDia` não tem limite inferior, então o banco precisa olhar **todos os agendamentos anteriores à data**. Com a massa do teste (2.060 registros) isso custa ~0,5 ms. Para medir o efeito do crescimento, foram inseridos **5 anos de histórico** (33.340 registros) dentro de uma transação desfeita ao final ([`plano-consulta.txt`](../k6/resultados/investigacao/plano-consulta.txt)):

| Consulta | Estratégia do banco | Tempo |
|---|---|---|
| Atual | Lê os 16.670 CONFIRMADO e descarta 16.660 | **6,0 ms** |
| Faixa fechada no dia: `data_hora >= :inicio AND data_hora < :fim` | Índice em `data_hora`, lê ~20 linhas | **0,08 ms** (cerca de 70 vezes mais rápido) |
| Sobreposição `tsrange(...) && tsrange(...)` | Índice GiST que a **exclusion constraint já criou** | **0,12 ms** |

A faixa fechada no dia é válida porque a **RN08 garante que todo agendamento começa e termina no mesmo dia**. Hoje o custo é pequeno. Mas o histórico só cresce, já que os cancelados nunca são apagados, e a consulta fica mais lenta a cada dia de uso. A mesma condição é usada na verificação de conflito do `POST /appointments`.

### 5. Outros pontos observados

- **5 idas ao banco por requisição:** validação da conexão, `BEGIN READ ONLY`, busca do serviço, busca dos agendamentos e `COMMIT`. A busca do serviço é repetida em toda requisição, embora o catálogo quase nunca mude.
- **JVM com SerialGC:** com 2 CPUs e 1 GB, a JVM escolhe o coletor de lixo mais simples, que pausa todas as threads. Ele pode explicar parte dos picos (máximo de 523 ms no B, contra p99 de 172 ms).
- **Variação de 8 a 15% entre repetições iguais**, por o k6, a aplicação e o banco rodarem na mesma máquina Windows com Docker Desktop. Diferenças menores do que isso não devem ser interpretadas.

## Propostas de melhoria

Em ordem de impacto esperado:

| # | Melhoria | Por quê | Evidência |
|---|---|---|---|
| 1 | **Limitar a consulta à faixa do dia** (`data_hora >= :inicio AND data_hora < :fim`) no RF05 e na RN04 | Tempo da consulta deixa de crescer com o histórico | Cerca de 70 vezes mais rápida com 5 anos de dados |
| 2 | **Cache do catálogo de serviços** (`@Cacheable`) | Elimina 1 das 2 consultas por requisição; o catálogo só muda por migração | 5 idas ao banco por requisição |
| 3 | **Cache da disponibilidade por dia e serviço**, invalidado ao criar ou cancelar | É muito lida e pouco alterada; tira carga da CPU da aplicação e do banco | Aplicação e banco perto do limite de CPU |
| 4 | **Escalar horizontalmente** (mais instâncias atrás de um balanceador) ou dar mais CPU | O gargalo é a CPU da aplicação | Com 4 CPUs, +18%, limitado pela máquina |
| 5 | **Limites e falha rápida**: timeout de consulta, `connectionTimeout` do Hikari menor e limite de requisições simultâneas (resposta 503) | Hoje a sobrecarga só aumenta a espera, sem limite | Erros 0%, tempo 3 vezes maior; FI-03 |
| 6 | **Ajustes da JVM**: G1GC explícito; reduzir o aquecimento com CDS/AOT do Spring | Menos pausas de GC; menos tempo até o desempenho estável | SerialGC escolhido automaticamente; aquecimento de minutos |
| 7 | **Rodar o k6 em outra máquina** nos próximos testes | Evita que o gerador de carga dispute CPU com o sistema testado | k6 usou ~1,5 a 2 núcleos |

O tamanho do pool de conexões (10) **não** foi o gargalo nestes experimentos. Com a CPU da aplicação saturada, aumentar o pool só aumentaria a disputa pela mesma CPU.

## Limitações destes experimentos

- 1 minuto por experimento, como pede o enunciado, é pouco para observar efeitos de longo prazo, como crescimento de memória ou pausas de GC maiores.
- Gerador de carga e sistema testado na mesma máquina, com variação de ~15% entre repetições.
- O modelo sem pausa mede capacidade máxima. Usuários reais fazem pausas entre ações, e o mesmo servidor suportaria muito mais do que 30 usuários reais.

## Como reproduzir

```bash
./k6/executar-experimentos.sh
```

Instruções detalhadas em [`k6/README.md`](../k6/README.md).

## Evidências

| Arquivo | Conteúdo |
|---|---|
| [`k6/resultados/experimento-A.txt`](../k6/resultados/experimento-A.txt) e [`experimento-B.txt`](../k6/resultados/experimento-B.txt) | Resumo das métricas pedidas |
| `k6/resultados/experimento-*-repeticao.*` | Repetições intercaladas |
| `k6/resultados/experimento-*-k6-completo.json` | Saída completa do k6 |
| `k6/resultados/recursos-*.txt` | CPU e memória dos containers durante cada experimento |
| `k6/resultados/rodada-1-aquecimento-30s/` e `rodada-2-aquecimento-2min/` | Rodadas com aquecimento insuficiente |
| `k6/resultados/investigacao/` | Experimento com 4 CPUs, uso de CPU da máquina e planos de execução da consulta |
