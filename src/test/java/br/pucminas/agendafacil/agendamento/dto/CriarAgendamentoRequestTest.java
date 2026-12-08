package br.pucminas.agendafacil.agendamento.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/** RN01 aplicada pelo Bean Validation no corpo do POST /appointments. */
class CriarAgendamentoRequestTest {

	static ValidatorFactory factory;
	static Validator validator;

	static final LocalDateTime DATA = LocalDateTime.of(2026, 12, 15, 10, 0);

	@BeforeAll
	static void criarValidator() {
		factory = Validation.buildDefaultValidatorFactory();
		validator = factory.getValidator();
	}

	@AfterAll
	static void fechar() {
		factory.close();
	}

	@Test
	@DisplayName("Requisição completa e válida não tem erros")
	void valida() {
		assertThat(erros(new CriarAgendamentoRequest("Ana Souza", "(31) 99999-9999", 1L, DATA))).isEmpty();
	}

	@Test
	@DisplayName("RN01: nome e contato são obrigatórios")
	void nomeEContatoObrigatorios() {
		Map<String, String> erros = erros(new CriarAgendamentoRequest(null, null, 1L, DATA));

		assertThat(erros).containsOnlyKeys("clienteNome", "clienteContato");
		assertThat(erros.get("clienteNome")).contains("é obrigatório");
	}

	@Test
	@DisplayName("RN01: nome precisa ter pelo menos 2 caracteres")
	void nomeCurto() {
		assertThat(erros(new CriarAgendamentoRequest("A", "ana@email.com", 1L, DATA)))
				.containsOnlyKeys("clienteNome");
	}

	@Test
	@DisplayName("RN01: contato precisa ser e-mail ou telefone válido")
	void contatoInvalido() {
		assertThat(erros(new CriarAgendamentoRequest("Ana", "123", 1L, DATA)))
				.containsEntry("clienteContato", "deve ser um e-mail válido ou um telefone com 10 ou 11 dígitos");
	}

	@Test
	@DisplayName("Serviço e data/hora são obrigatórios")
	void servicoEDataObrigatorios() {
		assertThat(erros(new CriarAgendamentoRequest("Ana", "ana@email.com", null, null)))
				.containsOnlyKeys("serviceId", "dataHora");
	}

	private static Map<String, String> erros(CriarAgendamentoRequest req) {
		return validator.validate(req).stream()
				.collect(Collectors.toMap(v -> v.getPropertyPath().toString(), ConstraintViolation::getMessage,
						(a, b) -> a + "; " + b));
	}

}
