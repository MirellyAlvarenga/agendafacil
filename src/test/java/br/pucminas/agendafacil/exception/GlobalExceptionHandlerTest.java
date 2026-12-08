package br.pucminas.agendafacil.exception;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.SQLException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Verifica o padrão único de erro da API, sem subir Spring nem banco. */
class GlobalExceptionHandlerTest {

	MockMvc mvc;

	@BeforeEach
	void setUp() {
		mvc = MockMvcBuilders.standaloneSetup(new FakeController())
				.setControllerAdvice(new GlobalExceptionHandler())
				.build();
	}

	@Test
	@DisplayName("ApiException vira { status, erro, mensagem } sem 'campos'")
	void apiException() throws Exception {
		mvc.perform(get("/fake/conflito"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.status").value(409))
				.andExpect(jsonPath("$.erro").value("HORARIO_INDISPONIVEL"))
				.andExpect(jsonPath("$.mensagem").value("O horário solicitado não está disponível"))
				.andExpect(jsonPath("$.campos").doesNotExist());
	}

	@Test
	@DisplayName("Validação com vários campos inválidos lista todos em 'campos'")
	void validacaoMultiplosCampos() throws Exception {
		mvc.perform(post("/fake/validar").contentType(MediaType.APPLICATION_JSON)
				.content("{\"nome\": \"\", \"contato\": \"nao-e-email\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.erro").value("VALIDACAO"))
				.andExpect(jsonPath("$.campos.length()").value(2))
				.andExpect(jsonPath("$.campos[0].campo").value("contato"))
				.andExpect(jsonPath("$.campos[1].campo").value("nome"));
	}

	@Test
	@DisplayName("JSON malformado retorna 400 REQUISICAO_INVALIDA")
	void jsonMalformado() throws Exception {
		mvc.perform(post("/fake/validar").contentType(MediaType.APPLICATION_JSON).content("{ quebrado"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.erro").value("REQUISICAO_INVALIDA"));
	}

	@Test
	@DisplayName("Parâmetro obrigatório ausente retorna 400 PARAMETRO_OBRIGATORIO")
	void parametroAusente() throws Exception {
		mvc.perform(get("/fake/param"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.erro").value("PARAMETRO_OBRIGATORIO"))
				.andExpect(jsonPath("$.campos[0].campo").value("data"));
	}

	@Test
	@DisplayName("Violação da exclusion constraint (23P01) vira 409 HORARIO_INDISPONIVEL")
	void exclusionViolation() throws Exception {
		mvc.perform(get("/fake/exclusion"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.erro").value("HORARIO_INDISPONIVEL"));
	}

	@Test
	@DisplayName("Erro inesperado vira 500 genérico, sem vazar detalhes internos")
	void erroInesperado() throws Exception {
		mvc.perform(get("/fake/explode"))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.erro").value("ERRO_INTERNO"))
				.andExpect(jsonPath("$.mensagem").value(
						"Não foi possível processar a solicitação. Nenhuma alteração foi realizada."));
	}

	// ------------------------------------------------------------------

	record FakeRequest(
			@NotBlank @Size(min = 2) String nome,
			@NotBlank @Email String contato) {
	}

	@RestController
	static class FakeController {

		@GetMapping("/fake/conflito")
		void conflito() {
			throw ConflitoException.horarioIndisponivel();
		}

		@PostMapping("/fake/validar")
		void validar(@Valid @RequestBody FakeRequest req) {
		}

		@GetMapping("/fake/param")
		void param(@RequestParam String data) {
		}

		@GetMapping("/fake/exclusion")
		void exclusion() {
			throw new DataIntegrityViolationException("conflito",
					new SQLException("conflicting key value violates exclusion constraint", "23P01"));
		}

		@GetMapping("/fake/explode")
		void explode() {
			throw new IllegalStateException("conexão com o banco perdida: senha=xyz");
		}

	}

}
