package br.pucminas.agendafacil.exception;

import org.springframework.http.HttpStatus;

import lombok.Getter;

/**
 * Exceção base das regras de negócio. Carrega o status HTTP e o código de erro
 * que o {@link GlobalExceptionHandler} devolve no corpo padrão:
 * <pre>{ "status": 409, "erro": "HORARIO_INDISPONIVEL", "mensagem": "..." }</pre>
 */
@Getter
public class ApiException extends RuntimeException {

	private final HttpStatus status;
	private final String codigo;

	public ApiException(HttpStatus status, String codigo, String mensagem) {
		super(mensagem);
		this.status = status;
		this.codigo = codigo;
	}

}
