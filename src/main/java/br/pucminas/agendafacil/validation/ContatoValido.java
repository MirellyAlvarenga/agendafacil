package br.pucminas.agendafacil.validation;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.METHOD;
import static java.lang.annotation.ElementType.PARAMETER;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

/**
 * RN01: o contato do cliente deve ser um e-mail válido ou um telefone com 10 ou 11 dígitos.
 * Máscaras são aceitas: "(31) 99999-9999" vira "31999999999" (11 dígitos) para a contagem.
 * Valores nulos ou vazios são considerados válidos aqui; quem os barra é o {@code @NotBlank}.
 */
@Documented
@Constraint(validatedBy = ContatoValidator.class)
@Target({ FIELD, METHOD, PARAMETER })
@Retention(RUNTIME)
public @interface ContatoValido {

	String message() default "deve ser um e-mail válido ou um telefone com 10 ou 11 dígitos";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

}
