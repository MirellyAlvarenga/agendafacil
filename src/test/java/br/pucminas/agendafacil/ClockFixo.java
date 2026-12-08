package br.pucminas.agendafacil;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * "Agora" fixo usado nos testes: segunda-feira, 14/12/2026, 09:10 em America/Sao_Paulo.
 * Com isso, regras que dependem do tempo (RN03, RF05 no dia de hoje) dão sempre o mesmo resultado,
 * não importa quando os testes rodem.
 */
public final class ClockFixo {

	public static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");

	/** Segunda-feira. */
	public static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 14, 9, 10);

	private ClockFixo() {
	}

	public static Clock clock() {
		return Clock.fixed(AGORA.atZone(ZONA).toInstant(), ZONA);
	}

}
