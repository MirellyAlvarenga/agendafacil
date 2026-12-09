#!/usr/bin/env bash
# =====================================================================
# AgendaFácil - Desafio 3: executa os experimentos de desempenho
#
#   1. sobe banco + aplicação (docker compose, app limitada a 2 CPUs e 1 GB)
#   2. carrega a massa de dados (k6/seed.sql)
#   3. aquecimento de 5 min com 20 VUs (JIT da JVM, pool de conexões, caches do PostgreSQL).
#      Com 2 CPUs, o compilador JIT disputa CPU com as requisições e a JVM leva vários minutos
#      para estabilizar. Com 30 s e com 2 min de aquecimento, o Experimento A saiu distorcido
#      (ver k6/resultados/rodada-1-* e rodada-2-*, e docs/DESEMPENHO.md).
#   4. Experimento A: 10 VUs por 1 minuto
#   5. Experimento B: 30 VUs por 1 minuto
#   6. Repetições intercaladas (A-repeticao e B-repeticao), para medir a variação do ambiente
#      e confirmar que a ordem de execução não distorceu a comparação.
#
# Durante cada experimento, o uso de CPU e memória dos containers é
# registrado em k6/resultados/recursos-<experimento>.txt.
#
# Uso (na raiz do projeto, no Git Bash, Linux ou macOS):
#   ./k6/executar-experimentos.sh
#
# Requisitos: Docker em execução. O k6 roda em container (não precisa instalar).
# =====================================================================
set -euo pipefail

cd "$(dirname "$0")/.."

K6_IMAGE="grafana/k6:2.4.0"
REDE="agendafacil_default"
URL_INTERNA="http://app:8080"
PAUSA_ENTRE_EXPERIMENTOS=15

# No Git Bash (Windows) evita que caminhos como /k6 sejam convertidos
export MSYS_NO_PATHCONV=1
PASTA_K6="$(pwd -W 2>/dev/null || pwd)/k6"

mkdir -p k6/resultados

echo ">> Subindo banco e aplicação (containers recriados: toda execução começa do zero)..."
docker compose up -d --build --force-recreate

echo ">> Aguardando a aplicação responder..."
for i in $(seq 1 60); do
  if [ "$(curl -s -m 2 -o /dev/null -w '%{http_code}' http://localhost:8080/services || true)" = "200" ]; then
    break
  fi
  sleep 2
done
curl -sf -m 5 http://localhost:8080/services > /dev/null || { echo "Aplicação não respondeu"; exit 1; }

echo ">> Carregando massa de dados..."
docker compose exec -T postgres psql -U agendafacil -d agendafacil -v ON_ERROR_STOP=1 < k6/seed.sql

rodar_k6() {
  local experimento=$1 vus=$2 duracao=$3
  docker run --rm --network "$REDE" \
    -v "$PASTA_K6:/k6" -w /k6 \
    "$K6_IMAGE" run --quiet \
    -e BASE_URL="$URL_INTERNA" -e VUS="$vus" -e DURATION="$duracao" -e EXPERIMENTO="$experimento" \
    disponibilidade.js
}

monitorar_recursos() {
  local arquivo=$1
  echo "momento | container | CPU | memória" > "$arquivo"
  while true; do
    docker stats --no-stream --format "{{.Name}} | {{.CPUPerc}} | {{.MemUsage}}" agendafacil-app agendafacil-postgres \
      | sed "s/^/$(date +%H:%M:%S) | /" >> "$arquivo" || true
    sleep 5
  done
}

experimento() {
  local nome=$1 vus=$2
  echo ">> Experimento $nome: $vus VUs por 1 minuto"
  monitorar_recursos "k6/resultados/recursos-$nome.txt" &
  local monitor=$!
  rodar_k6 "$nome" "$vus" "1m" || true   # thresholds não atingidos não devem interromper a sequência
  kill "$monitor" 2>/dev/null || true
  wait "$monitor" 2>/dev/null || true
}

echo ">> Aquecimento: 20 VUs por 5 min (resultado descartado)"
rodar_k6 "aquecimento" 20 "5m" > /dev/null || true
rm -f k6/resultados/experimento-aquecimento*
sleep "$PAUSA_ENTRE_EXPERIMENTOS"

experimento A 10
sleep "$PAUSA_ENTRE_EXPERIMENTOS"
experimento B 30
sleep "$PAUSA_ENTRE_EXPERIMENTOS"
experimento A-repeticao 10
sleep "$PAUSA_ENTRE_EXPERIMENTOS"
experimento B-repeticao 30

echo ">> Concluído. Resultados em k6/resultados/"
