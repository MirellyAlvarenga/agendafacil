package br.pucminas.agendafacil.exception;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Corpo padrão de erro de toda a API.
 * <p>
 * {@code campos} só aparece em erros de validação (400) e lista cada campo que falhou:
 * <pre>
 * { "status": 400, "erro": "VALIDACAO", "mensagem": "...",
 *   "campos": [ { "campo": "clienteContato", "mensagem": "..." } ] }
 * </pre>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErroResponse(int status, String erro, String mensagem, List<CampoErro> campos) {

	public ErroResponse(int status, String erro, String mensagem) {
		this(status, erro, mensagem, null);
	}

	public record CampoErro(String campo, String mensagem) {
	}

}
