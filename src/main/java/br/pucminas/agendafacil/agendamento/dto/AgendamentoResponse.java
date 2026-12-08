package br.pucminas.agendafacil.agendamento.dto;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;

import br.pucminas.agendafacil.agendamento.Agendamento;
import br.pucminas.agendafacil.agendamento.StatusAgendamento;

public record AgendamentoResponse(
		Long id,
		String clienteNome,
		String clienteContato,
		Long serviceId,
		String servicoNome,
		@JsonFormat(pattern = Formatos.DATA_HORA) LocalDateTime dataHora,
		@JsonFormat(pattern = Formatos.DATA_HORA) LocalDateTime dataHoraFim,
		StatusAgendamento status,
		@JsonFormat(pattern = Formatos.DATA_HORA_SEGUNDOS) LocalDateTime criadoEm,
		@JsonFormat(pattern = Formatos.DATA_HORA_SEGUNDOS) LocalDateTime canceladoEm) {

	/** Deve ser chamado dentro da transação (o serviço é carregado de forma lazy). */
	public static AgendamentoResponse de(Agendamento a) {
		return new AgendamentoResponse(
				a.getId(),
				a.getClienteNome(),
				a.getClienteContato(),
				a.getServico().getId(),
				a.getServico().getNome(),
				a.getDataHora(),
				a.getDataHoraFim(),
				a.getStatus(),
				a.getCriadoEm(),
				a.getCanceladoEm());
	}

}
