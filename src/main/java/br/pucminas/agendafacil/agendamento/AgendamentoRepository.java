package br.pucminas.agendafacil.agendamento;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AgendamentoRepository extends JpaRepository<Agendamento, Long> {

	// ---------------- RN04: verificação de conflito ----------------

	boolean existsByStatusAndDataHoraLessThanAndDataHoraFimGreaterThan(
			StatusAgendamento status, LocalDateTime fim, LocalDateTime inicio);

	/**
	 * Existe algum agendamento CONFIRMADO cujo intervalo se sobrepõe a [inicio, fim)?
	 * Condição: existente.dataHora < fim AND existente.dataHoraFim > inicio.
	 */
	default boolean existeConflito(LocalDateTime inicio, LocalDateTime fim) {
		return existsByStatusAndDataHoraLessThanAndDataHoraFimGreaterThan(StatusAgendamento.CONFIRMADO, fim, inicio);
	}

	// ---------------- RF05: horários ocupados no dia ----------------

	List<Agendamento> findByStatusAndDataHoraLessThanAndDataHoraFimGreaterThanOrderByDataHoraAsc(
			StatusAgendamento status, LocalDateTime fim, LocalDateTime inicio);

	/** Agendamentos CONFIRMADO que ocupam alguma parte do intervalo [inicio, fim). */
	default List<Agendamento> confirmadosEntre(LocalDateTime inicio, LocalDateTime fim) {
		return findByStatusAndDataHoraLessThanAndDataHoraFimGreaterThanOrderByDataHoraAsc(
				StatusAgendamento.CONFIRMADO, fim, inicio);
	}

	// ---------------- RF03: consultas (com o serviço já carregado) ----------------

	@Override
	@EntityGraph(attributePaths = "servico")
	Optional<Agendamento> findById(Long id);

	@EntityGraph(attributePaths = "servico")
	List<Agendamento> findAllByOrderByDataHoraAsc();

	@EntityGraph(attributePaths = "servico")
	List<Agendamento> findByStatusOrderByDataHoraAsc(StatusAgendamento status);

	@EntityGraph(attributePaths = "servico")
	List<Agendamento> findByDataHoraGreaterThanEqualAndDataHoraLessThanOrderByDataHoraAsc(
			LocalDateTime inicio, LocalDateTime fim);

	@EntityGraph(attributePaths = "servico")
	List<Agendamento> findByStatusAndDataHoraGreaterThanEqualAndDataHoraLessThanOrderByDataHoraAsc(
			StatusAgendamento status, LocalDateTime inicio, LocalDateTime fim);

}
