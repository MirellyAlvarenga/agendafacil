package br.pucminas.agendafacil.agendamento;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.pucminas.agendafacil.agendamento.dto.AgendamentoResponse;
import br.pucminas.agendafacil.agendamento.dto.CriarAgendamentoRequest;
import br.pucminas.agendafacil.agendamento.dto.DisponibilidadeResponse;
import br.pucminas.agendafacil.agendamento.dto.Formatos;
import br.pucminas.agendafacil.exception.ConflitoException;
import br.pucminas.agendafacil.exception.RecursoNaoEncontradoException;
import br.pucminas.agendafacil.exception.RegraNegocioException;
import br.pucminas.agendafacil.exception.SqlStates;
import br.pucminas.agendafacil.servico.Servico;
import br.pucminas.agendafacil.servico.ServicoRepository;
import lombok.RequiredArgsConstructor;

/**
 * Regras de negócio dos agendamentos.
 * <p>
 * RN07: o agendamento só é confirmado depois de todas as validações. Tudo acontece em uma
 * transação; se qualquer validação falhar, ou se der erro ao gravar, nada é persistido.
 * A gravação usa {@code saveAndFlush} para que erros do banco (inclusive a exclusion
 * constraint da RN04) aconteçam aqui dentro, e não só no commit.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AgendamentoService {

	static final String SERVICO_NAO_ENCONTRADO = "SERVICO_NAO_ENCONTRADO";
	static final String AGENDAMENTO_NAO_ENCONTRADO = "AGENDAMENTO_NAO_ENCONTRADO";
	static final String AGENDAMENTO_JA_CANCELADO = "AGENDAMENTO_JA_CANCELADO";
	static final String DATA_PASSADA = "DATA_PASSADA";
	static final String HORARIO_FORA_DO_SLOT = "HORARIO_FORA_DO_SLOT";
	static final String FORA_DO_EXPEDIENTE = "FORA_DO_EXPEDIENTE";

	private final AgendamentoRepository agendamentos;
	private final ServicoRepository servicos;
	private final HorarioFuncionamento horario;
	private final Clock clock;

	// ------------------------------------------------------------------
	// RF02 - Realizar agendamento
	// ------------------------------------------------------------------

	/**
	 * Ordem das validações (a RN01 é aplicada antes, pelo Bean Validation no controller):
	 * RN02 serviço existe -> RN03 data futura -> RN09 slot de 30 min -> RN08 expediente -> RN04 conflito.
	 */
	@Transactional
	public AgendamentoResponse criar(CriarAgendamentoRequest req) {
		Servico servico = buscarServico(req.serviceId());                       // RN02
		LocalDateTime agora = agora();
		LocalDateTime inicio = req.dataHora();

		if (!inicio.isAfter(agora)) {                                           // RN03
			throw new RegraNegocioException(DATA_PASSADA,
					"A data e hora do agendamento devem ser posteriores ao momento atual");
		}
		if (!horario.inicioNoSlot(inicio)) {                                    // RN09
			throw new RegraNegocioException(HORARIO_FORA_DO_SLOT,
					"O horário de início deve ser em intervalos de 30 minutos (ex.: 08:00, 08:30)");
		}
		LocalDateTime fim = Agendamento.calcularFim(inicio, servico);
		if (!horario.dentroDoExpediente(inicio, fim)) {                         // RN08
			throw new RegraNegocioException(FORA_DO_EXPEDIENTE,
					"O atendimento é de segunda a sábado, das 08:00 às 18:00, e o serviço deve terminar até as 18:00");
		}
		if (agendamentos.existeConflito(inicio, fim)) {                         // RN04
			throw ConflitoException.horarioIndisponivel();
		}

		Agendamento novo = Agendamento.confirmado(
				req.clienteNome().trim(), req.clienteContato().trim(), servico, inicio, agora);
		return AgendamentoResponse.de(gravar(novo));                            // RN07
	}

	// ------------------------------------------------------------------
	// RF03 - Consultar agendamentos
	// ------------------------------------------------------------------

	public List<AgendamentoResponse> listar(LocalDate data, StatusAgendamento status) {
		List<Agendamento> resultado;
		if (data == null && status == null) {
			resultado = agendamentos.findAllByOrderByDataHoraAsc();
		} else if (data == null) {
			resultado = agendamentos.findByStatusOrderByDataHoraAsc(status);
		} else if (status == null) {
			resultado = agendamentos.findByDataHoraGreaterThanEqualAndDataHoraLessThanOrderByDataHoraAsc(
					data.atStartOfDay(), data.plusDays(1).atStartOfDay());
		} else {
			resultado = agendamentos.findByStatusAndDataHoraGreaterThanEqualAndDataHoraLessThanOrderByDataHoraAsc(
					status, data.atStartOfDay(), data.plusDays(1).atStartOfDay());
		}
		return resultado.stream().map(AgendamentoResponse::de).toList();
	}

	public AgendamentoResponse buscar(Long id) {
		return AgendamentoResponse.de(buscarAgendamento(id));
	}

	// ------------------------------------------------------------------
	// RF04 - Cancelar agendamento
	// ------------------------------------------------------------------

	/**
	 * RN05: só cancela se existir (404) e ainda estiver CONFIRMADO (409).
	 * RN06: o horário fica livre porque a RN04 só considera agendamentos CONFIRMADO.
	 */
	@Transactional
	public AgendamentoResponse cancelar(Long id) {
		Agendamento agendamento = buscarAgendamento(id);
		if (agendamento.isCancelado()) {
			throw new ConflitoException(AGENDAMENTO_JA_CANCELADO, "Agendamento já cancelado");
		}
		agendamento.cancelar(agora());
		return AgendamentoResponse.de(gravar(agendamento));
	}

	// ------------------------------------------------------------------
	// RF05 - Disponibilidade
	// ------------------------------------------------------------------

	/**
	 * Inícios livres no dia para o serviço: slots de 30 min dentro do expediente (RN08/RN09),
	 * posteriores ao momento atual (RN03) e sem sobreposição com agendamentos CONFIRMADO (RN04).
	 * Data passada: 400. Domingo: lista vazia.
	 */
	public DisponibilidadeResponse disponibilidade(LocalDate data, Long serviceId) {
		Servico servico = buscarServico(serviceId);
		LocalDateTime agora = agora();
		if (data.isBefore(agora.toLocalDate())) {
			throw new RegraNegocioException(DATA_PASSADA, "Não é possível consultar disponibilidade de datas passadas");
		}

		int duracao = servico.getDuracaoMinutos();
		List<String> livres = List.of();
		if (horario.atendeNo(data)) {
			List<Agendamento> ocupados = agendamentos.confirmadosEntre(
					data.atStartOfDay(), data.plusDays(1).atStartOfDay());
			livres = horario.slotsDoDia(data, duracao).stream()
					.filter(inicio -> inicio.isAfter(agora))
					.filter(inicio -> ocupados.stream()
							.noneMatch(a -> a.sobrepoe(inicio, inicio.plusMinutes(duracao))))
					.map(Formatos.DATA_HORA_FORMATTER::format)
					.toList();
		}
		return new DisponibilidadeResponse(data, servico.getId(), servico.getNome(), duracao, livres);
	}

	// ------------------------------------------------------------------

	private Agendamento gravar(Agendamento agendamento) {
		try {
			return agendamentos.saveAndFlush(agendamento);
		} catch (DataIntegrityViolationException ex) {
			// Dois pedidos simultâneos passaram pela verificação da RN04: o banco barrou o segundo.
			if (SqlStates.isConflitoDeHorario(ex)) {
				throw ConflitoException.horarioIndisponivel();
			}
			throw ex;
		}
	}

	private Servico buscarServico(Long id) {
		return servicos.findById(id)
				.orElseThrow(() -> new RecursoNaoEncontradoException(SERVICO_NAO_ENCONTRADO, "Serviço não encontrado"));
	}

	private Agendamento buscarAgendamento(Long id) {
		return agendamentos.findById(id)
				.orElseThrow(() -> new RecursoNaoEncontradoException(AGENDAMENTO_NAO_ENCONTRADO,
						"Agendamento não encontrado"));
	}

	private LocalDateTime agora() {
		return LocalDateTime.now(clock);
	}

}
