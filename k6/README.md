# Testes de desempenho (k6)

Scripts do Desafio 3. A análise completa dos resultados está em [`docs/DESEMPENHO.md`](../docs/DESEMPENHO.md).

| Arquivo | Para que serve |
|---|---|
| [`disponibilidade.js`](disponibilidade.js) | Script k6: `GET /appointments/availability` com data e serviço aleatórios |
| [`seed.sql`](seed.sql) | Massa de dados: cerca de 2.000 agendamentos nos próximos 120 dias (**apaga os agendamentos existentes**) |
| [`executar-experimentos.sh`](executar-experimentos.sh) | Executa a sequência completa: ambiente, massa de dados, aquecimento, A, B e repetições |
| [`resultados/`](resultados/) | Métricas de cada experimento e uso de CPU e memória dos containers |

## Pré-requisitos

- Docker em execução.
- No Windows, rodar pelo **Git Bash**.

O k6 roda na imagem oficial `grafana/k6:2.4.0` e não precisa ser instalado.

## Execução completa (recomendada)

Na raiz do projeto:

```bash
./k6/executar-experimentos.sh
```

Leva cerca de 11 minutos:

1. Sobe PostgreSQL e aplicação com `docker compose`, recriando os containers. A aplicação fica limitada a **2 CPUs e 1 GB**.
2. Carrega a massa de dados (`seed.sql`).
3. Faz um **aquecimento de 5 minutos** com 20 VUs, cujo resultado é descartado.
4. **Experimento A**: 10 VUs por 1 minuto.
5. **Experimento B**: 30 VUs por 1 minuto.
6. **Repetições** A e B, intercaladas, para medir a variação do ambiente.

Ao final, `k6/resultados/` terá, para cada experimento:

| Arquivo | Conteúdo |
|---|---|
| `experimento-X.txt` | Resumo com as 4 métricas pedidas (tempo médio, p95, RPS e taxa de erros) |
| `experimento-X.json` | As mesmas métricas, mais mediana, p90, p99 e máximo |
| `experimento-X-k6-completo.json` | Saída completa do k6 |
| `recursos-X.txt` | CPU e memória da aplicação e do banco, amostrados a cada ~5 s |

## Execução manual de um experimento

Com o ambiente já no ar (`docker compose up -d`) e a massa carregada:

```bash
# Git Bash (Windows)
MSYS_NO_PATHCONV=1 docker run --rm --network agendafacil_default \
  -v "$(pwd -W)/k6:/k6" -w /k6 grafana/k6:2.4.0 run \
  -e BASE_URL=http://app:8080 -e VUS=10 -e DURATION=1m -e EXPERIMENTO=A \
  disponibilidade.js

# Linux / macOS: troque "$(pwd -W)" por "$(pwd)"
```

Para carregar a massa de dados manualmente:

```bash
docker compose exec -T postgres psql -U agendafacil -d agendafacil < k6/seed.sql
```

## Por que o aquecimento é longo

Com só 2 CPUs, o compilador JIT da JVM disputa CPU com as requisições, e a aplicação leva vários minutos para atingir o desempenho estável. Nas primeiras rodadas, com 30 s e com 2 min de aquecimento, o Experimento A rodou com a JVM ainda "fria" e saiu bem pior do que a repetição feita depois. Essas rodadas estão guardadas em `resultados/rodada-1-*` e `resultados/rodada-2-*` como evidência, e a explicação está em [`docs/DESEMPENHO.md`](../docs/DESEMPENHO.md).
