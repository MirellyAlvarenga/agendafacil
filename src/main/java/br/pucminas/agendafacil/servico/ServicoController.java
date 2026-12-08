package br.pucminas.agendafacil.servico;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/services")
@RequiredArgsConstructor
@Tag(name = "Serviços")
public class ServicoController {

	private final ServicoRepository servicos;

	@GetMapping
	@Transactional(readOnly = true)
	@Operation(summary = "RF01 - Lista os serviços disponíveis (nome, descrição, preço e duração)")
	public List<ServicoResponse> listar() {
		return servicos.findAll(Sort.by("id")).stream().map(ServicoResponse::de).toList();
	}

}
