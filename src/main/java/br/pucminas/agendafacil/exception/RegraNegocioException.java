package br.pucminas.agendafacil.exception;

import org.springframework.http.HttpStatus;

/** 400 - ex.: DATA_PASSADA (RN03), FORA_DO_EXPEDIENTE (RN08), HORARIO_FORA_DO_SLOT (RN09). */
public class RegraNegocioException extends ApiException {

	public RegraNegocioException(String codigo, String mensagem) {
		super(HttpStatus.BAD_REQUEST, codigo, mensagem);
	}

}
