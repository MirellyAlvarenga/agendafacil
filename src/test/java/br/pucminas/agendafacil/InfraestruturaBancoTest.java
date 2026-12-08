package br.pucminas.agendafacil;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.SQLException;
import java.time.Clock;
import java.time.ZoneId;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Garante que a infraestrutura de banco sobe como esperado:
 * migrações Flyway aplicadas, seed dos serviços e a exclusion constraint da RN04.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class InfraestruturaBancoTest {

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	Clock clock;

	@BeforeEach
	void limpar() {
		jdbc.update("DELETE FROM agendamento");
	}

	@Test
	@DisplayName("Flyway aplica V1 e V2 e cria os 4 serviços do seed")
	void seedDeServicos() {
		Integer migracoes = jdbc.queryForObject(
				"SELECT count(*) FROM flyway_schema_history WHERE success", Integer.class);
		assertThat(migracoes).isEqualTo(2);

		assertThat(jdbc.queryForList("SELECT nome FROM servico ORDER BY id", String.class))
				.containsExactly("Corte", "Barba", "Corte + Barba", "Coloração");
	}

	@Test
	@DisplayName("Clock da aplicação usa o fuso America/Sao_Paulo")
	void clockNoFusoCorreto() {
		assertThat(clock.getZone()).isEqualTo(ZoneId.of("America/Sao_Paulo"));
	}

	@Test
	@DisplayName("RN04 no banco: sobreposição entre CONFIRMADO é rejeitada com SQLSTATE 23P01")
	void constraintRejeitaSobreposicao() {
		inserir("2026-12-15 10:00", "2026-12-15 10:30", "CONFIRMADO");

		assertThatThrownBy(() -> inserir("2026-12-15 10:15", "2026-12-15 10:45", "CONFIRMADO"))
				.isInstanceOf(DataIntegrityViolationException.class)
				.satisfies(ex -> assertThat(sqlState(ex)).isEqualTo("23P01"));

		// Coloração das 9h00 às 10h30 também conflita com o corte das 10h00
		assertThatThrownBy(() -> inserir("2026-12-15 09:00", "2026-12-15 10:30", "CONFIRMADO"))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	@DisplayName("RN04 no banco: intervalo [início, fim) permite horários encostados")
	void constraintPermiteHorarioAdjacente() {
		inserir("2026-12-15 10:00", "2026-12-15 10:30", "CONFIRMADO");
		inserir("2026-12-15 10:30", "2026-12-15 11:00", "CONFIRMADO");

		assertThat(contar()).isEqualTo(2);
	}

	@Test
	@DisplayName("RN06 no banco: agendamento CANCELADO não bloqueia o horário")
	void canceladoNaoBloqueia() {
		jdbc.update("""
				INSERT INTO agendamento (cliente_nome, cliente_contato, servico_id, data_hora, data_hora_fim,
				                         status, criado_em, cancelado_em)
				VALUES ('Ana', 'ana@email.com', 1, '2026-12-15 10:00', '2026-12-15 10:30',
				        'CANCELADO', now(), now())
				""");
		inserir("2026-12-15 10:00", "2026-12-15 10:30", "CONFIRMADO");

		assertThat(contar()).isEqualTo(2);
	}

	// ------------------------------------------------------------------

	private void inserir(String inicio, String fim, String status) {
		jdbc.update("""
				INSERT INTO agendamento (cliente_nome, cliente_contato, servico_id, data_hora, data_hora_fim,
				                         status, criado_em)
				VALUES ('Cliente', 'cliente@email.com', 1, ?::timestamp, ?::timestamp, ?, now())
				""", inicio, fim, status);
	}

	private int contar() {
		return jdbc.queryForObject("SELECT count(*) FROM agendamento", Integer.class);
	}

	private static String sqlState(Throwable ex) {
		for (Throwable t = ex; t != null; t = t.getCause()) {
			if (t instanceof SQLException sql) {
				return sql.getSQLState();
			}
		}
		return null;
	}

}
