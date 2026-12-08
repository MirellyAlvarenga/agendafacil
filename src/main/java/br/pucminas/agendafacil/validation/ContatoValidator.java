package br.pucminas.agendafacil.validation;

import java.util.regex.Pattern;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class ContatoValidator implements ConstraintValidator<ContatoValido, String> {

	private static final Pattern EMAIL = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

	/** Só dígitos e os caracteres comuns de máscara: espaço, parênteses, hífen e ponto. */
	private static final Pattern CARACTERES_TELEFONE = Pattern.compile("^[0-9()\\-.\\s]+$");

	@Override
	public boolean isValid(String valor, ConstraintValidatorContext context) {
		if (valor == null || valor.isBlank()) {
			return true;
		}
		String contato = valor.trim();
		return EMAIL.matcher(contato).matches() || telefoneValido(contato);
	}

	static boolean telefoneValido(String contato) {
		if (!CARACTERES_TELEFONE.matcher(contato).matches()) {
			return false;
		}
		int digitos = contato.replaceAll("\\D", "").length();
		return digitos == 10 || digitos == 11;
	}

}
