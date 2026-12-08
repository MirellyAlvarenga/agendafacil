package br.pucminas.agendafacil.agendamento;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class HorarioFuncionamentoTest {

	static final LocalDate TERCA = LocalDate.of(2026, 12, 15);
	static final LocalDate SABADO = LocalDate.of(2026, 12, 19);
	static final LocalDate DOMINGO = LocalDate.of(2026, 12, 20);

	HorarioFuncionamento horario = new HorarioFuncionamento();

	@Test
	@DisplayName("Datas de referência caem nos dias da semana esperados")
	void datasDeReferencia() {
		assertThat(TERCA.getDayOfWeek()).isEqualTo(DayOfWeek.TUESDAY);
		assertThat(SABADO.getDayOfWeek()).isEqualTo(DayOfWeek.SATURDAY);
		assertThat(DOMINGO.getDayOfWeek()).isEqualTo(DayOfWeek.SUNDAY);
	}

	@Test
	@DisplayName("RN08: atende de segunda a sábado, não atende domingo")
	void diasDeAtendimento() {
		assertThat(horario.atendeNo(TERCA)).isTrue();
		assertThat(horario.atendeNo(SABADO)).isTrue();
		assertThat(horario.atendeNo(DOMINGO)).isFalse();
	}

	@ParameterizedTest(name = "{0} -> {1}")
	@CsvSource({
			"2026-12-15T08:00,    true",
			"2026-12-15T10:30,    true",
			"2026-12-15T10:15,    false",
			"2026-12-15T10:01,    false",
			"2026-12-15T10:00:30, false"
	})
	@DisplayName("RN09: início só em múltiplos de 30 minutos")
	void slotsDeTrintaMinutos(LocalDateTime inicio, boolean esperado) {
		assertThat(horario.inicioNoSlot(inicio)).isEqualTo(esperado);
	}

	@ParameterizedTest(name = "{0} até {1} -> {2}")
	@CsvSource({
			"2026-12-15T08:00, 2026-12-15T08:30, true",   // primeiro horário do dia
			"2026-12-15T07:30, 2026-12-15T08:00, false",  // começa antes de abrir
			"2026-12-15T17:30, 2026-12-15T18:00, true",   // Corte termina exatamente às 18:00
			"2026-12-15T17:00, 2026-12-15T18:30, false",  // Coloração passaria das 18:00
			"2026-12-15T18:00, 2026-12-15T18:30, false",  // começa no fechamento
			"2026-12-19T09:00, 2026-12-19T09:30, true",   // sábado
			"2026-12-20T09:00, 2026-12-20T09:30, false"   // domingo
	})
	@DisplayName("RN08: serviço precisa começar e terminar dentro do expediente")
	void expediente(LocalDateTime inicio, LocalDateTime fim, boolean esperado) {
		assertThat(horario.dentroDoExpediente(inicio, fim)).isEqualTo(esperado);
	}

	@Test
	@DisplayName("Slots do dia para um Corte (30 min): de 08:00 a 17:30")
	void slotsCorte() {
		var slots = horario.slotsDoDia(TERCA, 30);

		assertThat(slots).hasSize(20);
		assertThat(slots.get(0)).isEqualTo(TERCA.atTime(8, 0));
		assertThat(slots.get(slots.size() - 1)).isEqualTo(TERCA.atTime(17, 30));
	}

	@Test
	@DisplayName("Slots do dia para uma Coloração (90 min): o último começa às 16:30")
	void slotsColoracao() {
		var slots = horario.slotsDoDia(TERCA, 90);

		assertThat(slots).hasSize(18);
		assertThat(slots.get(slots.size() - 1)).isEqualTo(TERCA.atTime(16, 30));
	}

	@Test
	@DisplayName("Domingo não tem slots")
	void semSlotsNoDomingo() {
		assertThat(horario.slotsDoDia(DOMINGO, 30)).isEmpty();
	}

}
