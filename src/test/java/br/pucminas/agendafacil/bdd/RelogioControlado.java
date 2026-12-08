package br.pucminas.agendafacil.bdd;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Clock cujo "agora" pode ser ajustado pelos cenários BDD. */
public class RelogioControlado extends Clock {

	private final ZoneId zona;
	private volatile Instant instante;

	public RelogioControlado(LocalDateTime agora, ZoneId zona) {
		this.zona = zona;
		ajustarPara(agora);
	}

	public void ajustarPara(LocalDateTime agora) {
		this.instante = agora.atZone(zona).toInstant();
	}

	@Override
	public ZoneId getZone() {
		return zona;
	}

	@Override
	public Clock withZone(ZoneId outraZona) {
		return Clock.fixed(instante, outraZona);
	}

	@Override
	public Instant instant() {
		return instante;
	}

}
