package br.pucminas.agendafacil.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** RN01: contato deve ser e-mail válido ou telefone com 10/11 dígitos (máscara permitida). */
class ContatoValidatorTest {

	ContatoValidator validator = new ContatoValidator();

	@ParameterizedTest(name = "válido: \"{0}\"")
	@ValueSource(strings = {
			"ana@email.com",
			"ana.souza+agenda@empresa.com.br",
			"31999999999",          // celular, 11 dígitos
			"3133334444",           // fixo, 10 dígitos
			"(31) 99999-9999",      // com máscara
			"(31) 3333-4444",
			"31 99999.9999",
			"  ana@email.com  "     // espaços nas pontas são ignorados
	})
	void contatosValidos(String contato) {
		assertThat(validator.isValid(contato, null)).isTrue();
	}

	@ParameterizedTest(name = "inválido: \"{0}\"")
	@ValueSource(strings = {
			"ana@",
			"ana@email",
			"ana email.com",
			"12345",                // poucos dígitos
			"319999999999",         // 12 dígitos
			"+55 31 99999-9999",    // DDI deixa com 13 dígitos e usa '+'
			"(31) 9999X-9999",      // letra no meio
			"abc"
	})
	void contatosInvalidos(String contato) {
		assertThat(validator.isValid(contato, null)).isFalse();
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = "   ")
	void vazioFicaParaONotBlank(String contato) {
		assertThat(validator.isValid(contato, null)).isTrue();
	}

}
