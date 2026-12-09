-- =====================================================================
-- Massa de dados para os testes de desempenho.
--
-- ATENÇÃO: apaga todos os agendamentos antes de inserir. Use só no
-- ambiente de testes (docker compose).
--
-- Para os próximos 120 dias (segunda a sábado), cria:
--   * 10 agendamentos CONFIRMADO por dia (Corte, das 08:00 às 17:00, de hora em hora)
--   * 10 agendamentos CANCELADO por dia  (Corte, nos horários :30)
-- Total aproximado: 2.000 registros. Assim a consulta de disponibilidade
-- trabalha sobre uma tabela com volume e com os dois status, e cada dia
-- consultado tem metade dos horários ocupados.
-- As datas são relativas ao dia atual, para o script funcionar em qualquer data.
-- =====================================================================

BEGIN;

DELETE FROM agendamento;

INSERT INTO agendamento (cliente_nome, cliente_contato, servico_id, data_hora, data_hora_fim,
                         status, criado_em, cancelado_em)
SELECT 'Cliente Carga ' || row_number() OVER (),
       'carga@email.com',
       1,
       dia + hora,
       dia + hora + INTERVAL '30 minutes',
       'CONFIRMADO',
       now(),
       NULL
FROM generate_series(current_date + 1, current_date + 120, INTERVAL '1 day') AS dia,
     generate_series(8, 17) AS h(n), LATERAL (SELECT make_interval(hours => h.n)) AS x(hora)
WHERE extract(isodow FROM dia) < 7;

INSERT INTO agendamento (cliente_nome, cliente_contato, servico_id, data_hora, data_hora_fim,
                         status, criado_em, cancelado_em)
SELECT 'Cliente Cancelado ' || row_number() OVER (),
       'cancelado@email.com',
       1,
       dia + hora,
       dia + hora + INTERVAL '30 minutes',
       'CANCELADO',
       now(),
       now()
FROM generate_series(current_date + 1, current_date + 120, INTERVAL '1 day') AS dia,
     generate_series(8, 17) AS h(n), LATERAL (SELECT make_interval(hours => h.n, mins => 30)) AS x(hora)
WHERE extract(isodow FROM dia) < 7;

COMMIT;

ANALYZE agendamento;

SELECT status, count(*) AS total FROM agendamento GROUP BY status ORDER BY status;
