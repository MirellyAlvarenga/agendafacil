-- =====================================================================
-- AgendaFácil - schema inicial
-- =====================================================================

-- btree_gist permite combinar operadores de igualdade/escalares com
-- ranges em índices GiST. É "trusted" desde o PostgreSQL 13, então o
-- dono do banco pode criá-la sem superusuário.
CREATE EXTENSION IF NOT EXISTS btree_gist;

-- ---------------------------------------------------------------------
-- Serviços oferecidos (RF01)
-- ---------------------------------------------------------------------
CREATE TABLE servico (
    id               BIGSERIAL      PRIMARY KEY,
    nome             VARCHAR(100)   NOT NULL UNIQUE,
    descricao        VARCHAR(255)   NOT NULL,
    preco            NUMERIC(10, 2) NOT NULL CHECK (preco >= 0),
    duracao_minutos  INTEGER        NOT NULL CHECK (duracao_minutos > 0)
);

-- ---------------------------------------------------------------------
-- Agendamentos (RF02, RF03, RF04)
--
-- Datas são TIMESTAMP sem fuso: representam horário local de
-- America/Sao_Paulo (decisão documentada no README).
-- data_hora_fim é gravado (início + duração do serviço) para que a
-- exclusion constraint possa usá-lo.
-- ---------------------------------------------------------------------
CREATE TABLE agendamento (
    id               BIGSERIAL     PRIMARY KEY,
    cliente_nome     VARCHAR(100)  NOT NULL,
    cliente_contato  VARCHAR(150)  NOT NULL,
    servico_id       BIGINT        NOT NULL REFERENCES servico (id),
    data_hora        TIMESTAMP     NOT NULL,
    data_hora_fim    TIMESTAMP     NOT NULL,
    status           VARCHAR(20)   NOT NULL,
    criado_em        TIMESTAMP     NOT NULL,
    cancelado_em     TIMESTAMP,

    CONSTRAINT agendamento_status_valido
        CHECK (status IN ('CONFIRMADO', 'CANCELADO')),

    CONSTRAINT agendamento_fim_apos_inicio
        CHECK (data_hora_fim > data_hora),

    CONSTRAINT agendamento_cancelado_tem_data
        CHECK ((status = 'CANCELADO') = (cancelado_em IS NOT NULL)),

    -- RN04 garantida pelo banco, inclusive sob concorrência:
    -- dois agendamentos CONFIRMADO não podem ter intervalos sobrepostos.
    -- '[)' = fechado no início, aberto no fim (10:00-10:30 e 10:30-11:00 não conflitam).
    -- Agendamentos CANCELADO ficam fora da constraint (RN06).
    -- Violação gera SQLSTATE 23P01 (exclusion_violation) -> API responde 409.
    CONSTRAINT agendamento_sem_conflito_horario
        EXCLUDE USING gist (tsrange(data_hora, data_hora_fim, '[)') WITH &&)
        WHERE (status = 'CONFIRMADO')
);

CREATE INDEX idx_agendamento_data_hora ON agendamento (data_hora);
CREATE INDEX idx_agendamento_status    ON agendamento (status);
