package br.pucminas.agendafacil.exception;

import org.springframework.http.HttpStatus;

/** 404 - ex.: SERVICO_NAO_ENCONTRADO (RN02), AGENDAMENTO_NAO_ENCONTRADO (RN05). */
public class RecursoNaoEncontradoException extends ApiException {

	public RecursoNaoEncontradoException(String codigo, String mensagem) {
		super(HttpStatus.NOT_FOUND, codigo, mensagem);
	}

}
