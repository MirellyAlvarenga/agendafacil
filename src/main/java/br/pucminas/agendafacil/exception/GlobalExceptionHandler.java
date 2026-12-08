package br.pucminas.agendafacil.exception;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;

/**
 * Converte qualquer exceção no corpo padrão {@link ErroResponse}.
 * <p>
 * Importante para o Desafio 2 (Fault Injection): uma falha inesperada (ex.: erro
 * do banco no save) vira 500 com mensagem genérica, sem vazar stack trace ou SQL.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

	/** SQLSTATE do PostgreSQL para violação de exclusion constraint. */
	static final String EXCLUSION_VIOLATION = "23P01";

	@ExceptionHandler(ApiException.class)
	public ResponseEntity<ErroResponse> handleApi(ApiException ex) {
		return build(ex.getStatus(), ex.getCodigo(), ex.getMessage(), null);
	}

	/** Bean Validation no corpo (@Valid @RequestBody) - RN01. Lista todos os campos que falharam. */
	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ErroResponse> handleBodyValidation(MethodArgumentNotValidException ex) {
		// Um campo pode violar mais de uma anotação (ex.: "" viola @NotBlank e @Size);
		// devolvemos uma entrada por campo, com as mensagens juntas.
		Map<String, String> porCampo = ex.getBindingResult().getFieldErrors().stream()
				.collect(Collectors.groupingBy(FieldError::getField, TreeMap::new,
						Collectors.mapping(FieldError::getDefaultMessage,
								Collectors.collectingAndThen(Collectors.toCollection(TreeSet::new),
										msgs -> String.join("; ", msgs)))));
		List<ErroResponse.CampoErro> campos = porCampo.entrySet().stream()
				.map(e -> new ErroResponse.CampoErro(e.getKey(), e.getValue()))
				.toList();
		return build(HttpStatus.BAD_REQUEST, "VALIDACAO", "Um ou mais campos são inválidos", campos);
	}

	/** Bean Validation em parâmetros (@RequestParam, @PathVariable) validados pelo controller. */
	@ExceptionHandler(HandlerMethodValidationException.class)
	public ResponseEntity<ErroResponse> handleParamValidation(HandlerMethodValidationException ex) {
		List<ErroResponse.CampoErro> campos = ex.getParameterValidationResults().stream()
				.flatMap(r -> r.getResolvableErrors().stream()
						.map(e -> new ErroResponse.CampoErro(r.getMethodParameter().getParameterName(),
								e.getDefaultMessage())))
				.toList();
		return build(HttpStatus.BAD_REQUEST, "VALIDACAO", "Um ou mais parâmetros são inválidos", campos);
	}

	@ExceptionHandler(ConstraintViolationException.class)
	public ResponseEntity<ErroResponse> handleConstraintViolation(ConstraintViolationException ex) {
		List<ErroResponse.CampoErro> campos = ex.getConstraintViolations().stream()
				.map(v -> new ErroResponse.CampoErro(ultimoNo(v.getPropertyPath().toString()), v.getMessage()))
				.toList();
		return build(HttpStatus.BAD_REQUEST, "VALIDACAO", "Um ou mais parâmetros são inválidos", campos);
	}

	/** JSON malformado ou data em formato inválido (ex.: "15/12/2026"). */
	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<ErroResponse> handleNotReadable(HttpMessageNotReadableException ex) {
		return build(HttpStatus.BAD_REQUEST, "REQUISICAO_INVALIDA",
				"Corpo da requisição inválido ou mal formatado. Datas devem seguir o formato 2026-12-15T10:00", null);
	}

	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	public ResponseEntity<ErroResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
		return build(HttpStatus.BAD_REQUEST, "PARAMETRO_INVALIDO",
				"Valor inválido para o parâmetro '" + ex.getName() + "'",
				List.of(new ErroResponse.CampoErro(ex.getName(), "valor inválido: " + ex.getValue())));
	}

	@ExceptionHandler(MissingServletRequestParameterException.class)
	public ResponseEntity<ErroResponse> handleMissingParam(MissingServletRequestParameterException ex) {
		return build(HttpStatus.BAD_REQUEST, "PARAMETRO_OBRIGATORIO",
				"Parâmetro obrigatório ausente: '" + ex.getParameterName() + "'",
				List.of(new ErroResponse.CampoErro(ex.getParameterName(), "obrigatório")));
	}

	/**
	 * Rede de segurança da RN04: se dois pedidos concorrentes passarem pela verificação
	 * da aplicação, a exclusion constraint do banco rejeita o segundo (SQLSTATE 23P01).
	 * Qualquer outra violação de integridade é tratada como erro interno.
	 */
	@ExceptionHandler(DataIntegrityViolationException.class)
	public ResponseEntity<ErroResponse> handleDataIntegrity(DataIntegrityViolationException ex) {
		if (EXCLUSION_VIOLATION.equals(sqlState(ex))) {
			ConflitoException conflito = ConflitoException.horarioIndisponivel();
			return build(conflito.getStatus(), conflito.getCodigo(), conflito.getMessage(), null);
		}
		log.error("Violação de integridade inesperada", ex);
		return erroInterno();
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ErroResponse> handleUnexpected(Exception ex) {
		// Exceções do próprio Spring MVC (rota inexistente 404, 405, 415...) mantêm seu status.
		if (ex instanceof ErrorResponse er) {
			return fromErrorResponse(er);
		}
		log.error("Erro inesperado ao processar a requisição", ex);
		return erroInterno();
	}

	// ------------------------------------------------------------------

	static String sqlState(Throwable ex) {
		for (Throwable t = ex; t != null; t = t.getCause()) {
			if (t instanceof SQLException sql && sql.getSQLState() != null) {
				return sql.getSQLState();
			}
		}
		return null;
	}

	private ResponseEntity<ErroResponse> fromErrorResponse(ErrorResponse er) {
		HttpStatusCode code = er.getStatusCode();
		HttpStatus status = HttpStatus.resolve(code.value());
		String erro = status != null ? status.name() : "ERRO";
		String detalhe = er.getBody().getDetail() != null ? er.getBody().getDetail() : erro;
		return ResponseEntity.status(code).body(new ErroResponse(code.value(), erro, detalhe));
	}

	private ResponseEntity<ErroResponse> erroInterno() {
		return build(HttpStatus.INTERNAL_SERVER_ERROR, "ERRO_INTERNO",
				"Não foi possível processar a solicitação. Nenhuma alteração foi realizada.", null);
	}

	private static ResponseEntity<ErroResponse> build(HttpStatus status, String erro, String mensagem,
			List<ErroResponse.CampoErro> campos) {
		return ResponseEntity.status(status).body(new ErroResponse(status.value(), erro, mensagem, campos));
	}

	private static String ultimoNo(String path) {
		int i = path.lastIndexOf('.');
		return i >= 0 ? path.substring(i + 1) : path;
	}

}
