package br.pucminas.agendafacil.agendamento;

import java.time.LocalDateTime;

import br.pucminas.agendafacil.servico.Servico;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Agendamento de um serviço. Nunca é apagado: o cancelamento só muda o status (RF04).
 * O horário ocupado é o intervalo [dataHora, dataHoraFim), fechado no início e aberto no fim.
 */
@Entity
@Table(name = "agendamento")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Agendamento {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "cliente_nome", nullable = false, length = 100)
	private String clienteNome;

	@Column(name = "cliente_contato", nullable = false, length = 150)
	private String clienteContato;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "servico_id", nullable = false)
	private Servico servico;

	@Column(name = "data_hora", nullable = false)
	private LocalDateTime dataHora;

	@Column(name = "data_hora_fim", nullable = false)
	private LocalDateTime dataHoraFim;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private StatusAgendamento status;

	@Column(name = "criado_em", nullable = false)
	private LocalDateTime criadoEm;

	@Column(name = "cancelado_em")
	private LocalDateTime canceladoEm;

	/**
	 * Cria um agendamento já CONFIRMADO. Só deve ser chamado pelo service depois que
	 * todas as validações passaram (RN07). O fim é calculado pela duração do serviço (RN04).
	 */
	public static Agendamento confirmado(String clienteNome, String clienteContato, Servico servico,
			LocalDateTime inicio, LocalDateTime agora) {
		Agendamento a = new Agendamento();
		a.clienteNome = clienteNome;
		a.clienteContato = clienteContato;
		a.servico = servico;
		a.dataHora = inicio;
		a.dataHoraFim = calcularFim(inicio, servico);
		a.status = StatusAgendamento.CONFIRMADO;
		a.criadoEm = agora;
		return a;
	}

	public static LocalDateTime calcularFim(LocalDateTime inicio, Servico servico) {
		return inicio.plusMinutes(servico.getDuracaoMinutos());
	}

	public boolean isCancelado() {
		return status == StatusAgendamento.CANCELADO;
	}

	/**
	 * RN04: o intervalo [inicio, fim) se sobrepõe ao deste agendamento quando
	 * {@code inicio < dataHoraFim} e {@code fim > dataHora}.
	 */
	public boolean sobrepoe(LocalDateTime inicio, LocalDateTime fim) {
		return inicio.isBefore(dataHoraFim) && fim.isAfter(dataHora);
	}

	/** RF04: muda o status e registra quando foi cancelado. A RN05 é verificada no service. */
	public void cancelar(LocalDateTime agora) {
		this.status = StatusAgendamento.CANCELADO;
		this.canceladoEm = agora;
	}

}
