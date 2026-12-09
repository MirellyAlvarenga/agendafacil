// =====================================================================
// AgendaFácil - Desafio 3: teste de desempenho do RF05
//   GET /appointments/availability?data=AAAA-MM-DD&serviceId=N
//
// Cada usuário virtual (VU) repete, sem pausa, consultas de disponibilidade
// para um dia útil aleatório dos próximos 30 dias e um serviço aleatório.
// É o endpoint com mais lógica e acesso ao banco da API: busca o serviço,
// consulta os agendamentos do dia e calcula os horários livres.
//
// Parâmetros (variáveis de ambiente, -e NOME=valor):
//   BASE_URL     URL da API                    (padrão: http://localhost:8080)
//   VUS          usuários virtuais simultâneos (padrão: 10)
//   DURATION     duração do experimento        (padrão: 1m)
//   EXPERIMENTO  nome usado nos arquivos de resultado (padrão: manual)
//
// Uso: veja k6/README.md ou rode k6/executar-experimentos.sh
// =====================================================================
import http from 'k6/http';
import { check } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const VUS = parseInt(__ENV.VUS || '10', 10);
const DURATION = __ENV.DURATION || '1m';
const EXPERIMENTO = __ENV.EXPERIMENTO || 'manual';

export const options = {
  vus: VUS,
  duration: DURATION,
  summaryTrendStats: ['avg', 'min', 'med', 'max', 'p(90)', 'p(95)', 'p(99)'],
  // Limites usados só como referência no relatório (não há meta obrigatória no enunciado).
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<500'],
  },
  tags: { experimento: EXPERIMENTO },
};

// --- Datas de teste: próximos 30 dias de atendimento (segunda a sábado) ---
// Calculadas no fuso de São Paulo (UTC-3, sem horário de verão desde 2019),
// sempre a partir de amanhã, para não esbarrar na regra de data passada.
const UM_DIA_MS = 24 * 60 * 60 * 1000;
const hojeSP = new Date(Date.now() - 3 * 60 * 60 * 1000);
const DIAS_UTEIS = [];
for (let i = 1; DIAS_UTEIS.length < 30; i++) {
  const d = new Date(hojeSP.getTime() + i * UM_DIA_MS);
  if (d.getUTCDay() !== 0) {
    DIAS_UTEIS.push(d.toISOString().slice(0, 10));
  }
}
const SERVICOS = [1, 2, 3, 4]; // Corte, Barba, Corte + Barba, Coloração (seed V2)

function aleatorio(lista) {
  return lista[Math.floor(Math.random() * lista.length)];
}

export default function () {
  const data = aleatorio(DIAS_UTEIS);
  const serviceId = aleatorio(SERVICOS);

  const res = http.get(`${BASE_URL}/appointments/availability?data=${data}&serviceId=${serviceId}`, {
    tags: { name: 'GET /appointments/availability' },
  });

  check(res, {
    'status 200': (r) => r.status === 200,
    'corpo com horariosDisponiveis': (r) => {
      try {
        return Array.isArray(r.json('horariosDisponiveis'));
      } catch (e) {
        return false;
      }
    },
  });
}

// --- Relatório: as 4 métricas pedidas no enunciado, mais alguns extras ---
export function handleSummary(data) {
  const m = data.metrics;
  const dur = m.http_req_duration.values;
  const reqs = m.http_reqs.values;
  const falhas = m.http_req_failed.values;
  const checks = m.checks ? m.checks.values : { rate: 0 };

  const resultado = {
    experimento: EXPERIMENTO,
    endpoint: 'GET /appointments/availability',
    vus: VUS,
    duracao: DURATION,
    executadoEm: new Date().toISOString(),
    requisicoes: reqs.count,
    rps: arred(reqs.rate),
    tempoMedioMs: arred(dur.avg),
    medianaMs: arred(dur.med),
    p90Ms: arred(dur['p(90)']),
    p95Ms: arred(dur['p(95)']),
    p99Ms: arred(dur['p(99)']),
    maximoMs: arred(dur.max),
    taxaErros: falhas.rate,
    checksOk: checks.rate,
  };

  const texto = `
==================== AgendaFácil - Experimento ${EXPERIMENTO} ====================
Endpoint ............ GET /appointments/availability
Usuários virtuais ... ${VUS}
Duração ............. ${DURATION}
Requisições ......... ${resultado.requisicoes}

Tempo médio ......... ${resultado.tempoMedioMs} ms
Percentil 95 (p95) .. ${resultado.p95Ms} ms
Requisições/s (RPS) . ${resultado.rps}
Taxa de erros ....... ${(resultado.taxaErros * 100).toFixed(2)} %

(mediana ${resultado.medianaMs} ms | p90 ${resultado.p90Ms} ms | p99 ${resultado.p99Ms} ms | máx ${resultado.maximoMs} ms | checks ok ${(resultado.checksOk * 100).toFixed(2)} %)
=================================================================================
`;

  return {
    stdout: texto,
    [`resultados/experimento-${EXPERIMENTO}.json`]: JSON.stringify(resultado, null, 2),
    [`resultados/experimento-${EXPERIMENTO}.txt`]: texto,
    [`resultados/experimento-${EXPERIMENTO}-k6-completo.json`]: JSON.stringify(data, null, 2),
  };
}

function arred(v) {
  return Math.round(v * 100) / 100;
}
