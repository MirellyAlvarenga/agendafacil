package br.pucminas.agendafacil.agendamento.dto;

import java.time.format.DateTimeFormatter;

/** Formatos de data da API (fuso America/Sao_Paulo, sem offset). */
public final class Formatos {

	/** Ex.: 2026-12-15T10:00 - mesmo formato aceito no POST /appointments. */
	public static final String DATA_HORA = "yyyy-MM-dd'T'HH:mm";

	public static final String DATA_HORA_SEGUNDOS = "yyyy-MM-dd'T'HH:mm:ss";

	public static final DateTimeFormatter DATA_HORA_FORMATTER = DateTimeFormatter.ofPattern(DATA_HORA);

	private Formatos() {
	}

}
