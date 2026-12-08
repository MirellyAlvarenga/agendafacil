package br.pucminas.agendafacil.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import br.pucminas.agendafacil.bdd.ApiCliente.Resposta;

/** Estado de um cenário: última resposta da API, último agendamento criado e ids dos serviços. */
public class ContextoCenario {

	private final ApiCliente api;
	private final Map<String, Long> servicosPorNome = new HashMap<>();

	private Resposta ultimaResposta;
	private Long agendamentoId;

	public ContextoCenario(ApiCliente api) {
		this.api = api;
	}

	public ApiCliente api() {
		return api;
	}

	public Resposta ultimaResposta() {
		assertThat(ultimaResposta).as("nenhuma requisição foi feita neste cenário").isNotNull();
		return ultimaResposta;
	}

	public Resposta registrar(Resposta resposta) {
		this.ultimaResposta = resposta;
		return resposta;
	}

	public Long agendamentoId() {
		assertThat(agendamentoId).as("nenhum agendamento foi criado neste cenário").isNotNull();
		return agendamentoId;
	}

	public void agendamentoId(Long id) {
		this.agendamentoId = id;
	}

	/** Id do serviço pelo nome, consultando GET /services (RF01) na primeira vez. */
	public long idDoServico(String nome) {
		if (servicosPorNome.isEmpty()) {
			Resposta r = api.get("/services");
			List<Map<String, Object>> servicos = r.json("$");
			servicos.forEach(s -> servicosPorNome.put((String) s.get("nome"), ((Number) s.get("id")).longValue()));
		}
		assertThat(servicosPorNome).as("serviço cadastrado").containsKey(nome);
		return servicosPorNome.get(nome);
	}

}
