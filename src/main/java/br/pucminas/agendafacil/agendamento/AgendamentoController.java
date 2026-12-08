package br.pucminas.agendafacil.agendamento;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import br.pucminas.agendafacil.agendamento.dto.AgendamentoResponse;
import br.pucminas.agendafacil.agendamento.dto.CriarAgendamentoRequest;
import br.pucminas.agendafacil.agendamento.dto.DisponibilidadeResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/appointments")
@RequiredArgsConstructor
@Tag(name = "Agendamentos")
public class AgendamentoController {

	private final AgendamentoService service;

	@PostMapping
	@Operation(summary = "RF02 - Realiza um agendamento",
			description = "Aplica RN01 a RN04, RN08 e RN09. Retorna 201 com o agendamento CONFIRMADO.")
	public ResponseEntity<AgendamentoResponse> criar(@Valid @RequestBody CriarAgendamentoRequest req) {
		AgendamentoResponse criado = service.criar(req);
		URI location = ServletUriComponentsBuilder.fromCurrentRequest()
				.path("/{id}").buildAndExpand(criado.id()).toUri();
		return ResponseEntity.created(location).body(criado);
	}

	@GetMapping
	@Operation(summary = "RF03 - Lista os agendamentos, com filtros opcionais por data e status")
	public List<AgendamentoResponse> listar(
			@Parameter(example = "2026-12-15")
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
			@RequestParam(required = false) StatusAgendamento status) {
		return service.listar(data, status);
	}

	@GetMapping("/{id}")
	@Operation(summary = "RF03 - Consulta um agendamento pelo id")
	public AgendamentoResponse buscar(@PathVariable Long id) {
		return service.buscar(id);
	}

	@PatchMapping("/{id}/cancel")
	@Operation(summary = "RF04 - Cancela um agendamento CONFIRMADO (RN05) e libera o horário (RN06)")
	public AgendamentoResponse cancelar(@PathVariable Long id) {
		return service.cancelar(id);
	}

	@GetMapping("/availability")
	@Operation(summary = "RF05 - Horários de início livres no dia para o serviço")
	public DisponibilidadeResponse disponibilidade(
			@Parameter(example = "2026-12-15")
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
			@Parameter(example = "1")
			@RequestParam Long serviceId) {
		return service.disponibilidade(data, serviceId);
	}

}
