package br.pucminas.agendafacil.agendamento;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import br.pucminas.agendafacil.servico.Servico;

class AgendamentoTest {

	static final Servico CORTE = new Servico(1L, "Corte", "Corte", new BigDecimal("40.00"), 30);
	static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 14, 9, 10);

	/** Corte de 30 min marcado às 10:00 -> ocupa [10:00, 10:30). */
	Agendamento corteDasDez = Agendamento.confirmado("Ana", "ana@email.com", CORTE,
			LocalDateTime.of(2026, 12, 15, 10, 0), AGORA);

	@Test
	@DisplayName("Ao confirmar, o fim é calculado pela duração do serviço")
	void calculaFim() {
		assertThat(corteDasDez.getDataHoraFim()).isEqualTo(LocalDateTime.of(2026, 12, 15, 10, 30));
		assertThat(corteDasDez.getStatus()).isEqualTo(StatusAgendamento.CONFIRMADO);
		assertThat(corteDasDez.getCriadoEm()).isEqualTo(AGORA);
		assertThat(corteDasDez.getCanceladoEm()).isNull();
	}

	@ParameterizedTest(name = "[{0}, {1}) conflita? {2}")
	@CsvSource({
			"2026-12-15T10:15, 2026-12-15T10:45, true",   // outro Corte às 10:15
			"2026-12-15T10:00, 2026-12-15T10:30, true",   // mesmo horário
			"2026-12-15T09:00, 2026-12-15T10:30, true",   // Coloração 09:00-10:30 invade o Corte
			"2026-12-15T09:30, 2026-12-15T11:00, true",   // intervalo que engloba o Corte
			"2026-12-15T10:30, 2026-12-15T11:00, false",  // começa quando o Corte termina
			"2026-12-15T09:30, 2026-12-15T10:00, false"   // termina quando o Corte começa
	})
	@DisplayName("RN04: regra de sobreposição com intervalo [início, fim)")
	void sobreposicao(LocalDateTime inicio, LocalDateTime fim, boolean conflitoEsperado) {
		assertThat(corteDasDez.sobrepoe(inicio, fim)).isEqualTo(conflitoEsperado);
	}

	@Test
	@DisplayName("RF04: cancelar muda o status e registra canceladoEm")
	void cancelar() {
		LocalDateTime momento = AGORA.plusHours(1);
		corteDasDez.cancelar(momento);

		assertThat(corteDasDez.isCancelado()).isTrue();
		assertThat(corteDasDez.getCanceladoEm()).isEqualTo(momento);
	}

}
