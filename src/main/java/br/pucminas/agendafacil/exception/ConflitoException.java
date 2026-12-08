package br.pucminas.agendafacil.exception;

import org.springframework.http.HttpStatus;

/** 409 - ex.: HORARIO_INDISPONIVEL (RN04), AGENDAMENTO_JA_CANCELADO (RN05). */
public class ConflitoException extends ApiException {

	public static final String HORARIO_INDISPONIVEL = "HORARIO_INDISPONIVEL";

	public ConflitoException(String codigo, String mensagem) {
		super(HttpStatus.CONFLICT, codigo, mensagem);
	}

	public static ConflitoException horarioIndisponivel() {
		return new ConflitoException(HORARIO_INDISPONIVEL, "O horário solicitado não está disponível");
	}

}
