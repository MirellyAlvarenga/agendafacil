package br.pucminas.agendafacil.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;

import br.pucminas.agendafacil.bdd.ApiCliente.Resposta;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;

/** Passos de consulta de serviços (RF01) e de disponibilidade de horários (RF05). */
public class ConsultaSteps {

	@Autowired
	ContextoCenario contexto;

	// ---------------- RF01 ----------------

	@Quando("o cliente consulta os serviços disponíveis")
	public void oClienteConsultaOsServicosDisponiveis() {
		contexto.registrar(contexto.api().get("/services"));
	}

	@E("devem ser listados os serviços:")
	public void devemSerListadosOsServicos(List<Map<String, String>> esperados) {
		List<Map<String, Object>> servicos = contexto.ultimaResposta().json("$");
		assertThat(servicos).hasSize(esperados.size());
		for (int i = 0; i < esperados.size(); i++) {
			Map<String, String> esperado = esperados.get(i);
			Map<String, Object> obtido = servicos.get(i);
			assertThat(obtido.get("nome")).isEqualTo(esperado.get("nome"));
			assertThat(((Number) obtido.get("duracaoMinutos")).intValue())
					.isEqualTo(Integer.parseInt(esperado.get("duracaoMinutos")));
			assertThat(new BigDecimal(obtido.get("preco").toString()))
					.isEqualByComparingTo(esperado.get("preco"));
			assertThat((String) obtido.get("descricao")).isNotBlank();
		}
	}

	// ---------------- RF05 ----------------

	@Quando("o cliente consulta os horários disponíveis do serviço {string} em {string}")
	public void oClienteConsultaOsHorariosDisponiveis(String servico, String data) {
		contexto.registrar(consultarDisponibilidade(servico, data));
	}

	@Dado("que o horário {string} está disponível para o serviço {string}")
	public void queOHorarioEstaDisponivel(String dataHora, String servico) {
		oHorarioDeveEstarDisponivel(dataHora, servico);
	}

	@E("o horário {string} deve estar disponível para o serviço {string}")
	public void oHorarioDeveEstarDisponivel(String dataHora, String servico) {
		assertThat(horariosLivres(servico, dataHora)).contains(dataHora);
	}

	@E("o horário {string} não deve estar mais disponível para o serviço {string}")
	public void oHorarioNaoDeveEstarMaisDisponivel(String dataHora, String servico) {
		assertThat(horariosLivres(servico, dataHora)).doesNotContain(dataHora);
	}

	@E("os horários disponíveis devem incluir:")
	public void osHorariosDisponiveisDevemIncluir(List<String> horarios) {
		assertThat(horariosDaUltimaResposta()).containsAll(horarios);
	}

	@E("os horários disponíveis não devem incluir:")
	public void osHorariosDisponiveisNaoDevemIncluir(List<String> horarios) {
		assertThat(horariosDaUltimaResposta()).doesNotContainAnyElementsOf(horarios);
	}

	@Entao("o primeiro horário disponível deve ser {string}")
	public void oPrimeiroHorarioDisponivelDeveSer(String dataHora) {
		assertThat(horariosDaUltimaResposta()).first().isEqualTo(dataHora);
	}

	@E("o último horário disponível deve ser {string}")
	public void oUltimoHorarioDisponivelDeveSer(String dataHora) {
		assertThat(horariosDaUltimaResposta()).last().isEqualTo(dataHora);
	}

	@E("não deve haver horários disponíveis")
	public void naoDeveHaverHorariosDisponiveis() {
		assertThat(horariosDaUltimaResposta()).isEmpty();
	}

	// ------------------------------------------------------------------

	private Resposta consultarDisponibilidade(String servico, String data) {
		return contexto.api().get("/appointments/availability?data=" + data
				+ "&serviceId=" + contexto.idDoServico(servico));
	}

	/** Consulta a disponibilidade do dia de {@code dataHora} sem alterar a "última resposta" do cenário. */
	private List<String> horariosLivres(String servico, String dataHora) {
		Resposta r = consultarDisponibilidade(servico, dataHora.substring(0, 10));
		assertThat(r.status()).as(r.toString()).isEqualTo(200);
		return r.json("$.horariosDisponiveis");
	}

	private List<String> horariosDaUltimaResposta() {
		Resposta r = contexto.ultimaResposta();
		assertThat(r.status()).as(r.toString()).isEqualTo(200);
		return r.json("$.horariosDisponiveis");
	}

}
