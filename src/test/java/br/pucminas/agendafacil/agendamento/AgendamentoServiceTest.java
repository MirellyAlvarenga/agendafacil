package br.pucminas.agendafacil.agendamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import br.pucminas.agendafacil.ClockFixo;
import br.pucminas.agendafacil.agendamento.dto.AgendamentoResponse;
import br.pucminas.agendafacil.agendamento.dto.CriarAgendamentoRequest;
import br.pucminas.agendafacil.agendamento.dto.DisponibilidadeResponse;
import br.pucminas.agendafacil.exception.ApiException;
import br.pucminas.agendafacil.servico.Servico;
import br.pucminas.agendafacil.servico.ServicoRepository;

/**
 * Testes unitários das regras de negócio. Repositórios são mocks; o relógio é fixo em
 * segunda-feira, 14/12/2026, 09:10 ({@link ClockFixo}).
 */
@ExtendWith(MockitoExtension.class)
class AgendamentoServiceTest {

	static final Servico CORTE = new Servico(1L, "Corte", "Corte", new BigDecimal("40.00"), 30);
	static final Servico COLORACAO = new Servico(4L, "Coloração", "Coloração", new BigDecimal("120.00"), 90);

	static final LocalDateTime AGORA = ClockFixo.AGORA;                 // seg 14/12/2026 09:10
	static final LocalDate HOJE = AGORA.toLocalDate();
	static final LocalDate TERCA = LocalDate.of(2026, 12, 15);
	static final LocalDate DOMINGO = LocalDate.of(2026, 12, 20);

	@Mock
	AgendamentoRepository agendamentos;

	@Mock
	ServicoRepository servicos;

	AgendamentoService service;

	@BeforeEach
	void setUp() {
		service = new AgendamentoService(agendamentos, servicos, new HorarioFuncionamento(), ClockFixo.clock());
	}

	// ==================================================================
	@Nested
	@DisplayName("RF02 - Realizar agendamento")
	class Criar {

		@Test
		@DisplayName("Sucesso: grava CONFIRMADO com fim calculado pela duração")
		void sucesso() {
			dadoServico(CORTE);
			when(agendamentos.existeConflito(TERCA.atTime(10, 0), TERCA.atTime(10, 30))).thenReturn(false);
			gravacaoDevolveOProprioObjeto();

			AgendamentoResponse resposta = service.criar(pedido(CORTE, TERCA.atTime(10, 0)));

			assertThat(resposta.status()).isEqualTo(StatusAgendamento.CONFIRMADO);
			assertThat(resposta.dataHoraFim()).isEqualTo(TERCA.atTime(10, 30));
			assertThat(resposta.servicoNome()).isEqualTo("Corte");
			assertThat(resposta.criadoEm()).isEqualTo(AGORA);
		}

		@Test
		@DisplayName("Remove espaços extras do nome e do contato antes de gravar")
		void normalizaTexto() {
			dadoServico(CORTE);
			gravacaoDevolveOProprioObjeto();

			service.criar(new CriarAgendamentoRequest("  Ana  ", " ana@email.com ", 1L, TERCA.atTime(10, 0)));

			ArgumentCaptor<Agendamento> captor = ArgumentCaptor.forClass(Agendamento.class);
			verify(agendamentos).saveAndFlush(captor.capture());
			assertThat(captor.getValue().getClienteNome()).isEqualTo("Ana");
			assertThat(captor.getValue().getClienteContato()).isEqualTo("ana@email.com");
		}

		@Test
		@DisplayName("RN02: serviço inexistente -> 404 SERVICO_NAO_ENCONTRADO")
		void servicoInexistente() {
			when(servicos.findById(99L)).thenReturn(Optional.empty());

			esperaErro(() -> service.criar(new CriarAgendamentoRequest("Ana", "ana@email.com", 99L, TERCA.atTime(10, 0))),
					HttpStatus.NOT_FOUND, "SERVICO_NAO_ENCONTRADO");
			nadaFoiGravado();
		}

		@Test
		@DisplayName("RN03: data passada -> 400 DATA_PASSADA")
		void dataPassada() {
			dadoServico(CORTE);

			esperaErro(() -> service.criar(pedido(CORTE, HOJE.atTime(8, 30))), HttpStatus.BAD_REQUEST, "DATA_PASSADA");
			nadaFoiGravado();
		}

		@Test
		@DisplayName("RN03: exatamente o momento atual também é recusado")
		void momentoAtual() {
			dadoServico(CORTE);

			esperaErro(() -> service.criar(pedido(CORTE, AGORA)), HttpStatus.BAD_REQUEST, "DATA_PASSADA");
		}

		@Test
		@DisplayName("RN03: mais tarde no mesmo dia é permitido")
		void maisTardeHoje() {
			dadoServico(CORTE);
			gravacaoDevolveOProprioObjeto();

			assertThat(service.criar(pedido(CORTE, HOJE.atTime(9, 30))).status())
					.isEqualTo(StatusAgendamento.CONFIRMADO);
		}

		@Test
		@DisplayName("RN09: início fora do slot de 30 min -> 400 HORARIO_FORA_DO_SLOT")
		void foraDoSlot() {
			dadoServico(CORTE);

			esperaErro(() -> service.criar(pedido(CORTE, TERCA.atTime(10, 15))),
					HttpStatus.BAD_REQUEST, "HORARIO_FORA_DO_SLOT");
			nadaFoiGravado();
		}

		@Test
		@DisplayName("RN08: Coloração às 17:00 terminaria 18:30 -> 400 FORA_DO_EXPEDIENTE")
		void coloracaoPassaDoFechamento() {
			dadoServico(COLORACAO);

			esperaErro(() -> service.criar(pedido(COLORACAO, TERCA.atTime(17, 0))),
					HttpStatus.BAD_REQUEST, "FORA_DO_EXPEDIENTE");
			nadaFoiGravado();
		}

		@Test
		@DisplayName("RN08: antes de abrir -> 400 FORA_DO_EXPEDIENTE")
		void antesDeAbrir() {
			dadoServico(CORTE);

			esperaErro(() -> service.criar(pedido(CORTE, TERCA.atTime(7, 30))),
					HttpStatus.BAD_REQUEST, "FORA_DO_EXPEDIENTE");
		}

		@Test
		@DisplayName("RN08: domingo -> 400 FORA_DO_EXPEDIENTE")
		void domingo() {
			dadoServico(CORTE);

			esperaErro(() -> service.criar(pedido(CORTE, DOMINGO.atTime(10, 0))),
					HttpStatus.BAD_REQUEST, "FORA_DO_EXPEDIENTE");
		}

		@Test
		@DisplayName("RN08: Corte às 17:30 termina exatamente às 18:00 e é aceito")
		void ultimoHorarioDoDia() {
			dadoServico(CORTE);
			gravacaoDevolveOProprioObjeto();

			assertThat(service.criar(pedido(CORTE, TERCA.atTime(17, 30))).dataHoraFim())
					.isEqualTo(TERCA.atTime(18, 0));
		}

		@Test
		@DisplayName("RN04: conflito com agendamento CONFIRMADO -> 409 HORARIO_INDISPONIVEL")
		void conflito() {
			dadoServico(COLORACAO);
			when(agendamentos.existeConflito(TERCA.atTime(9, 0), TERCA.atTime(10, 30))).thenReturn(true);

			esperaErro(() -> service.criar(pedido(COLORACAO, TERCA.atTime(9, 0))),
					HttpStatus.CONFLICT, "HORARIO_INDISPONIVEL");
			nadaFoiGravado();
		}

		@Test
		@DisplayName("RN04 sob concorrência: exclusion constraint (23P01) no save -> 409 HORARIO_INDISPONIVEL")
		void conflitoDetectadoPeloBanco() {
			dadoServico(CORTE);
			when(agendamentos.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("exclusion",
					new SQLException("conflicting key value violates exclusion constraint", "23P01")));

			esperaErro(() -> service.criar(pedido(CORTE, TERCA.atTime(10, 0))),
					HttpStatus.CONFLICT, "HORARIO_INDISPONIVEL");
		}

		@Test
		@DisplayName("RN07: outro erro de integridade no save é propagado (vira 500 no handler)")
		void outroErroDeIntegridade() {
			dadoServico(CORTE);
			DataIntegrityViolationException erro = new DataIntegrityViolationException("fk",
					new SQLException("violates foreign key constraint", "23503"));
			when(agendamentos.saveAndFlush(any())).thenThrow(erro);

			assertThatThrownBy(() -> service.criar(pedido(CORTE, TERCA.atTime(10, 0)))).isSameAs(erro);
		}

	}

	// ==================================================================
	@Nested
	@DisplayName("RF03 - Consultar agendamentos")
	class Consultar {

		@Test
		@DisplayName("Sem filtros: lista tudo")
		void semFiltros() {
			when(agendamentos.findAllByOrderByDataHoraAsc()).thenReturn(List.of(agendamentoCorte(TERCA.atTime(10, 0))));

			assertThat(service.listar(null, null)).hasSize(1);
		}

		@Test
		@DisplayName("Filtro por data: busca de 00:00 do dia até 00:00 do dia seguinte")
		void filtroPorData() {
			service.listar(TERCA, null);

			verify(agendamentos).findByDataHoraGreaterThanEqualAndDataHoraLessThanOrderByDataHoraAsc(
					TERCA.atStartOfDay(), TERCA.plusDays(1).atStartOfDay());
		}

		@Test
		@DisplayName("Filtro por status")
		void filtroPorStatus() {
			service.listar(null, StatusAgendamento.CANCELADO);

			verify(agendamentos).findByStatusOrderByDataHoraAsc(StatusAgendamento.CANCELADO);
		}

		@Test
		@DisplayName("Filtro por data e status")
		void filtroPorDataEStatus() {
			service.listar(TERCA, StatusAgendamento.CONFIRMADO);

			verify(agendamentos).findByStatusAndDataHoraGreaterThanEqualAndDataHoraLessThanOrderByDataHoraAsc(
					StatusAgendamento.CONFIRMADO, TERCA.atStartOfDay(), TERCA.plusDays(1).atStartOfDay());
		}

		@Test
		@DisplayName("Id inexistente -> 404 AGENDAMENTO_NAO_ENCONTRADO")
		void idInexistente() {
			when(agendamentos.findById(42L)).thenReturn(Optional.empty());

			esperaErro(() -> service.buscar(42L), HttpStatus.NOT_FOUND, "AGENDAMENTO_NAO_ENCONTRADO");
		}

	}

	// ==================================================================
	@Nested
	@DisplayName("RF04 - Cancelar agendamento")
	class Cancelar {

		@Test
		@DisplayName("Sucesso: status CANCELADO, canceladoEm = agora, gravado com saveAndFlush")
		void sucesso() {
			Agendamento existente = agendamentoCorte(TERCA.atTime(10, 0));
			when(agendamentos.findById(7L)).thenReturn(Optional.of(existente));
			gravacaoDevolveOProprioObjeto();

			AgendamentoResponse resposta = service.cancelar(7L);

			assertThat(resposta.status()).isEqualTo(StatusAgendamento.CANCELADO);
			assertThat(resposta.canceladoEm()).isEqualTo(AGORA);
			verify(agendamentos).saveAndFlush(existente);
		}

		@Test
		@DisplayName("RN05: id inexistente -> 404 AGENDAMENTO_NAO_ENCONTRADO")
		void inexistente() {
			when(agendamentos.findById(7L)).thenReturn(Optional.empty());

			esperaErro(() -> service.cancelar(7L), HttpStatus.NOT_FOUND, "AGENDAMENTO_NAO_ENCONTRADO");
			nadaFoiGravado();
		}

		@Test
		@DisplayName("RN05: já cancelado -> 409 AGENDAMENTO_JA_CANCELADO, sem alterar canceladoEm")
		void jaCancelado() {
			Agendamento existente = agendamentoCorte(TERCA.atTime(10, 0));
			LocalDateTime primeiroCancelamento = AGORA.minusDays(1);
			existente.cancelar(primeiroCancelamento);
			when(agendamentos.findById(7L)).thenReturn(Optional.of(existente));

			esperaErro(() -> service.cancelar(7L), HttpStatus.CONFLICT, "AGENDAMENTO_JA_CANCELADO");
			assertThat(existente.getCanceladoEm()).isEqualTo(primeiroCancelamento);
			nadaFoiGravado();
		}

	}

	// ==================================================================
	@Nested
	@DisplayName("RF05 - Disponibilidade")
	class Disponibilidade {

		@Test
		@DisplayName("Dia livre: todos os slots do expediente, de 08:00 até o último que termina às 18:00")
		void diaLivre() {
			dadoServico(CORTE);
			when(agendamentos.confirmadosEntre(any(), any())).thenReturn(List.of());

			DisponibilidadeResponse resposta = service.disponibilidade(TERCA, 1L);

			assertThat(resposta.horariosDisponiveis()).hasSize(20)
					.startsWith("2026-12-15T08:00")
					.endsWith("2026-12-15T17:30");
			assertThat(resposta.duracaoMinutos()).isEqualTo(30);
		}

		@Test
		@DisplayName("RN04 + duração: Corte às 10:00 bloqueia 09:00, 09:30 e 10:00 para a Coloração")
		void considerarDuracao() {
			dadoServico(COLORACAO);
			when(agendamentos.confirmadosEntre(TERCA.atStartOfDay(), TERCA.plusDays(1).atStartOfDay()))
					.thenReturn(List.of(agendamentoCorte(TERCA.atTime(10, 0))));

			List<String> livres = service.disponibilidade(TERCA, 4L).horariosDisponiveis();

			assertThat(livres)
					.contains("2026-12-15T08:00", "2026-12-15T08:30", "2026-12-15T10:30", "2026-12-15T16:30")
					.doesNotContain("2026-12-15T09:00", "2026-12-15T09:30", "2026-12-15T10:00", "2026-12-15T17:00");
		}

		@Test
		@DisplayName("RN03: no dia de hoje (09:10), só horários a partir de 09:30")
		void hojeSoHorariosFuturos() {
			dadoServico(CORTE);
			when(agendamentos.confirmadosEntre(any(), any())).thenReturn(List.of());

			List<String> livres = service.disponibilidade(HOJE, 1L).horariosDisponiveis();

			assertThat(livres).first().isEqualTo("2026-12-14T09:30");
			assertThat(livres).doesNotContain("2026-12-14T09:00");
		}

		@Test
		@DisplayName("RN08: domingo devolve lista vazia, sem consultar agendamentos")
		void domingoVazio() {
			dadoServico(CORTE);

			assertThat(service.disponibilidade(DOMINGO, 1L).horariosDisponiveis()).isEmpty();
			verifyNoInteractions(agendamentos);
		}

		@Test
		@DisplayName("Data passada -> 400 DATA_PASSADA")
		void dataPassada() {
			dadoServico(CORTE);

			esperaErro(() -> service.disponibilidade(HOJE.minusDays(1), 1L), HttpStatus.BAD_REQUEST, "DATA_PASSADA");
		}

		@Test
		@DisplayName("RN02: serviço inexistente -> 404 SERVICO_NAO_ENCONTRADO")
		void servicoInexistente() {
			when(servicos.findById(99L)).thenReturn(Optional.empty());

			esperaErro(() -> service.disponibilidade(TERCA, 99L), HttpStatus.NOT_FOUND, "SERVICO_NAO_ENCONTRADO");
		}

	}

	// ==================================================================

	private void dadoServico(Servico servico) {
		when(servicos.findById(servico.getId())).thenReturn(Optional.of(servico));
	}

	private void gravacaoDevolveOProprioObjeto() {
		when(agendamentos.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
	}

	private void nadaFoiGravado() {
		verify(agendamentos, never()).saveAndFlush(any());
		verify(agendamentos, never()).save(any());
	}

	private static CriarAgendamentoRequest pedido(Servico servico, LocalDateTime dataHora) {
		return new CriarAgendamentoRequest("Ana Souza", "(31) 99999-9999", servico.getId(), dataHora);
	}

	private static Agendamento agendamentoCorte(LocalDateTime inicio) {
		return Agendamento.confirmado("Bruno", "bruno@email.com", CORTE, inicio, AGORA.minusDays(2));
	}

	private static void esperaErro(ThrowingCallable chamada, HttpStatus status, String codigo) {
		assertThatThrownBy(chamada)
				.isInstanceOfSatisfying(ApiException.class, ex -> {
					assertThat(ex.getStatus()).isEqualTo(status);
					assertThat(ex.getCodigo()).isEqualTo(codigo);
				});
	}

}
