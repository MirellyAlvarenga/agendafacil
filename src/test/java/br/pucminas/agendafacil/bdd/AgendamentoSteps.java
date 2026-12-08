package br.pucminas.agendafacil.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;

import br.pucminas.agendafacil.agendamento.AgendamentoRepository;
import br.pucminas.agendafacil.bdd.ApiCliente.Resposta;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;

/** Passos de agendamento (RF02), cancelamento (RF04) e verificações comuns de resposta. */
public class AgendamentoSteps {

	@Autowired
	ContextoCenario contexto;

	@Autowired
	RelogioControlado relogio;

	@Autowired
	AgendamentoRepository agendamentos;

	// ==================================================================
	// Dado
	// ==================================================================

	@Dado("que o momento atual é {string}")
	public void queOMomentoAtualE(String dataHora) {
		relogio.ajustarPara(LocalDateTime.parse(dataHora));
	}

	@Dado("que existe o serviço {string} com duração de {int} minutos")
	public void queExisteOServico(String nome, int duracao) {
		Resposta servicos = contexto.api().get("/services");
		List<Integer> duracoes = servicos.json("$[?(@.nome == '" + nome + "')].duracaoMinutos");
		assertThat(duracoes).as("serviço %s cadastrado", nome).containsExactly(duracao);
	}

	@Dado("que existe um agendamento confirmado do serviço {string} para {string}")
	public void queExisteUmAgendamentoConfirmado(String servico, String dataHora) {
		Resposta r = solicitar("Cliente Existente", "existente@email.com", contexto.idDoServico(servico), dataHora);
		assertThat(r.status()).as("pré-condição: criar agendamento (%s)", r).isEqualTo(201);
		contexto.agendamentoId(((Number) r.json("$.id")).longValue());
	}

	@Dado("que existe um agendamento cancelado do serviço {string} para {string}")
	public void queExisteUmAgendamentoCancelado(String servico, String dataHora) {
		queExisteUmAgendamentoConfirmado(servico, dataHora);
		Resposta r = contexto.api().patch("/appointments/" + contexto.agendamentoId() + "/cancel");
		assertThat(r.status()).as("pré-condição: cancelar agendamento (%s)", r).isEqualTo(200);
	}

	// ==================================================================
	// Quando
	// ==================================================================

	@Quando("o cliente {string} solicita um agendamento do serviço {string} para {string}")
	public void oClienteSolicitaUmAgendamento(String cliente, String servico, String dataHora) {
		registrarCriacao(solicitar(cliente, "cliente@email.com", contexto.idDoServico(servico), dataHora));
	}

	@Quando("o cliente {string} solicita um agendamento do serviço de id {long} para {string}")
	public void oClienteSolicitaAgendamentoPorId(String cliente, long serviceId, String dataHora) {
		registrarCriacao(solicitar(cliente, "cliente@email.com", serviceId, dataHora));
	}

	@Quando("um cliente envia um agendamento com nome {string} e contato {string} para o serviço {string} em {string}")
	public void umClienteEnviaUmAgendamento(String nome, String contato, String servico, String dataHora) {
		registrarCriacao(solicitar(nome, contato, contexto.idDoServico(servico), dataHora));
	}

	@Quando("o cliente solicita o cancelamento desse agendamento")
	public void oClienteSolicitaOCancelamentoDesseAgendamento() {
		contexto.registrar(contexto.api().patch("/appointments/" + contexto.agendamentoId() + "/cancel"));
	}

	@Quando("o cliente solicita o cancelamento do agendamento de id {long}")
	public void oClienteSolicitaOCancelamentoDoAgendamentoDeId(long id) {
		contexto.registrar(contexto.api().patch("/appointments/" + id + "/cancel"));
	}

	// ==================================================================
	// Então
	// ==================================================================

	@Entao("o sistema deve responder com status {int}")
	public void oSistemaDeveResponderComStatus(int status) {
		Resposta r = contexto.ultimaResposta();
		assertThat(r.status()).as(r.toString()).isEqualTo(status);
	}

	@Entao("o sistema deve confirmar o agendamento")
	public void oSistemaDeveConfirmarOAgendamento() {
		oSistemaDeveResponderComStatus(201);
		assertThat((String) contexto.ultimaResposta().json("$.status")).isEqualTo("CONFIRMADO");
	}

	@Entao("o sistema deve rejeitar a solicitação com status {int} e erro {string}")
	public void oSistemaDeveRejeitarASolicitacao(int status, String erro) {
		oSistemaDeveResponderComStatus(status);
		assertThat((String) contexto.ultimaResposta().json("$.erro")).isEqualTo(erro);
	}

	@E("a mensagem deve ser {string}")
	public void aMensagemDeveSer(String mensagem) {
		assertThat((String) contexto.ultimaResposta().json("$.mensagem")).isEqualTo(mensagem);
	}

	@E("os campos inválidos devem ser:")
	public void osCamposInvalidosDevemSer(List<String> campos) {
		List<String> retornados = contexto.ultimaResposta().json("$.campos[*].campo");
		assertThat(retornados).containsExactlyInAnyOrderElementsOf(campos);
	}

	@E("o agendamento deve terminar em {string}")
	public void oAgendamentoDeveTerminarEm(String dataHoraFim) {
		assertThat((String) contexto.ultimaResposta().json("$.dataHoraFim")).isEqualTo(dataHoraFim);
	}

	@Entao("o status do agendamento deve ser {string}")
	public void oStatusDoAgendamentoDeveSer(String status) {
		oSistemaDeveResponderComStatus(200);
		// confere a resposta e também o que ficou gravado, consultando de novo pela API
		assertThat((String) contexto.ultimaResposta().json("$.status")).isEqualTo(status);
		Resposta consulta = contexto.api().get("/appointments/" + contexto.agendamentoId());
		assertThat((String) consulta.json("$.status")).isEqualTo(status);
	}

	@E("outro cliente deve conseguir agendar o serviço {string} para {string}")
	public void outroClienteDeveConseguirAgendar(String servico, String dataHora) {
		Resposta r = solicitar("Outro Cliente", "outro@email.com", contexto.idDoServico(servico), dataHora);
		assertThat(r.status()).as(r.toString()).isEqualTo(201);
	}

	@E("deve existir apenas {int} agendamento gravado")
	public void deveExistirApenasAgendamentoGravado(int quantidade) {
		assertThat(agendamentos.count()).isEqualTo(quantidade);
	}

	@E("nenhum agendamento deve ter sido gravado")
	public void nenhumAgendamentoDeveTerSidoGravado() {
		assertThat(agendamentos.count()).isZero();
	}

	// ==================================================================

	private Resposta solicitar(String nome, String contato, long serviceId, String dataHora) {
		return contexto.api().post("/appointments", """
				{ "clienteNome": "%s", "clienteContato": "%s", "serviceId": %d, "dataHora": "%s" }
				""".formatted(nome, contato, serviceId, dataHora));
	}

	private void registrarCriacao(Resposta r) {
		contexto.registrar(r);
		if (r.status() == 201) {
			contexto.agendamentoId(((Number) r.json("$.id")).longValue());
		}
	}

}
