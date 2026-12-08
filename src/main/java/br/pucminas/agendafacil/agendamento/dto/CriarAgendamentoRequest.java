package br.pucminas.agendafacil.agendamento.dto;

import java.time.LocalDateTime;

import br.pucminas.agendafacil.validation.ContatoValido;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Corpo do POST /appointments (RF02). As anotações implementam a RN01. */
public record CriarAgendamentoRequest(

		@Schema(example = "Ana Souza")
		@NotBlank(message = "é obrigatório")
		@Size(min = 2, max = 100, message = "deve ter entre 2 e 100 caracteres")
		String clienteNome,

		@Schema(example = "(31) 99999-9999", description = "E-mail ou telefone com 10 ou 11 dígitos")
		@NotBlank(message = "é obrigatório")
		@Size(max = 150, message = "deve ter no máximo 150 caracteres")
		@ContatoValido
		String clienteContato,

		@Schema(example = "1")
		@NotNull(message = "é obrigatório")
		Long serviceId,

		@Schema(example = "2026-12-15T10:00", type = "string")
		@NotNull(message = "é obrigatório")
		LocalDateTime dataHora) {
}
