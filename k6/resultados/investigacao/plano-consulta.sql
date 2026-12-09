BEGIN;
INSERT INTO agendamento (cliente_nome, cliente_contato, servico_id, data_hora, data_hora_fim, status, criado_em, cancelado_em)
SELECT 'Historico', 'h@email.com', 1, dia + x.hora, dia + x.hora + INTERVAL '30 minutes', st.status, now(),
       CASE WHEN st.status = 'CANCELADO' THEN now() END
FROM generate_series(current_date - 5*365, current_date - 1, INTERVAL '1 day') AS dia,
     generate_series(8, 17) AS h(n),
     (VALUES ('CONFIRMADO', 0), ('CANCELADO', 30)) AS st(status, mins),
     LATERAL (SELECT make_interval(hours => h.n, mins => st.mins)) AS x(hora)
WHERE extract(isodow FROM dia) < 7;
ANALYZE agendamento;
SELECT count(*) AS total_com_historico FROM agendamento;

\echo '--- (1) consulta ATUAL: data_hora < fim AND data_hora_fim > inicio'
EXPLAIN (ANALYZE, COSTS OFF, TIMING ON) SELECT * FROM agendamento
 WHERE status='CONFIRMADO' AND data_hora < '2027-03-19' AND data_hora_fim > '2027-03-18' ORDER BY data_hora;

\echo '--- (2) faixa fechada no dia (válido pela RN08: agendamento começa e termina no mesmo dia)'
EXPLAIN (ANALYZE, COSTS OFF, TIMING ON) SELECT * FROM agendamento
 WHERE status='CONFIRMADO' AND data_hora >= '2027-03-18' AND data_hora < '2027-03-19' ORDER BY data_hora;

\echo '--- (3) sobreposição de intervalos, usando o índice GiST da exclusion constraint'
EXPLAIN (ANALYZE, COSTS OFF, TIMING ON) SELECT * FROM agendamento
 WHERE status='CONFIRMADO' AND tsrange(data_hora, data_hora_fim, '[)') && tsrange('2027-03-18', '2027-03-19', '[)') ORDER BY data_hora;
ROLLBACK;
SELECT count(*) AS total_apos_rollback FROM agendamento;
