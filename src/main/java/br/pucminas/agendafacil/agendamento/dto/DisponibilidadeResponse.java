package br.pucminas.agendafacil.agendamento.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Resposta do RF05. {@code horariosDisponiveis} traz inícios no formato 2026-12-15T10:00,
 * prontos para serem enviados no campo dataHora do POST /appointments.
 */
public record DisponibilidadeResponse(
		LocalDate data,
		Long serviceId,
		String servicoNome,
		Integer duracaoMinutos,
		List<String> horariosDisponiveis) {
}
