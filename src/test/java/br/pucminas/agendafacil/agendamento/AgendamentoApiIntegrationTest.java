package br.pucminas.agendafacil.agendamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import br.pucminas.agendafacil.ClockFixoTestConfig;
import br.pucminas.agendafacil.TestcontainersConfiguration;

/**
 * Exercita a API completa (controller -> service -> JPA -> PostgreSQL real via Testcontainers).
 * O relógio está fixo em segunda-feira, 14/12/2026, 09:10. As datas usadas são terça, 15/12/2026.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({ TestcontainersConfiguration.class, ClockFixoTestConfig.class })
class AgendamentoApiIntegrationTest {

	static final long CORTE = 1L;
	static final long COLORACAO = 4L;

	@Autowired
	MockMvc mvc;

	@Autowired
	AgendamentoRepository agendamentos;

	@BeforeEach
	void limpar() {
		agendamentos.deleteAll();
	}

	// ---------------- RF01 ----------------

	@Test
	@DisplayName("RF01: GET /services lista os 4 serviços com preço e duração")
	void listarServicos() throws Exception {
		mvc.perform(get("/services"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(4))
				.andExpect(jsonPath("$[0].nome").value("Corte"))
				.andExpect(jsonPath("$[0].duracaoMinutos").value(30))
				.andExpect(jsonPath("$[3].nome").value("Coloração"))
				.andExpect(jsonPath("$[3].preco").value(120.00))
				.andExpect(jsonPath("$[3].duracaoMinutos").value(90));
	}

	// ---------------- RF02 ----------------

	@Test
	@DisplayName("RF02: POST /appointments cria CONFIRMADO, devolve 201, Location e fim calculado")
	void criarComSucesso() throws Exception {
		criar("Ana Souza", "(31) 99999-9999", CORTE, "2026-12-15T10:00")
				.andExpect(status().isCreated())
				.andExpect(header().string("Location", endsWith("/appointments/" + idDoUltimo())))
				.andExpect(jsonPath("$.status").value("CONFIRMADO"))
				.andExpect(jsonPath("$.servicoNome").value("Corte"))
				.andExpect(jsonPath("$.dataHora").value("2026-12-15T10:00"))
				.andExpect(jsonPath("$.dataHoraFim").value("2026-12-15T10:30"))
				.andExpect(jsonPath("$.criadoEm").value("2026-12-14T09:10:00"))
				.andExpect(jsonPath("$.canceladoEm").doesNotExist());
	}

	@Test
	@DisplayName("RN01: vários campos inválidos -> 400 VALIDACAO com a lista 'campos'")
	void validacaoDeCampos() throws Exception {
		mvc.perform(post("/appointments").contentType(MediaType.APPLICATION_JSON).content("""
				{ "clienteNome": "A", "clienteContato": "123" }
				"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.erro").value("VALIDACAO"))
				.andExpect(jsonPath("$.campos[*].campo")
						.value(hasItems("clienteContato", "clienteNome", "dataHora", "serviceId")));
		assertThat(agendamentos.count()).isZero();
	}

	@Test
	@DisplayName("Data em formato errado -> 400 REQUISICAO_INVALIDA")
	void dataMalFormatada() throws Exception {
		criar("Ana", "ana@email.com", CORTE, "15/12/2026 10:00")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.erro").value("REQUISICAO_INVALIDA"));
	}

	@Test
	@DisplayName("RN02: serviço inexistente -> 404")
	void servicoInexistente() throws Exception {
		criar("Ana", "ana@email.com", 999L, "2026-12-15T10:00")
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.erro").value("SERVICO_NAO_ENCONTRADO"))
				.andExpect(jsonPath("$.mensagem").value("Serviço não encontrado"));
	}

	@Test
	@DisplayName("RN03: data passada -> 400 DATA_PASSADA")
	void dataPassada() throws Exception {
		criar("Ana", "ana@email.com", CORTE, "2026-12-14T08:00")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.erro").value("DATA_PASSADA"));
	}

	@Test
	@DisplayName("RN08: Coloração às 17:00 -> 400 FORA_DO_EXPEDIENTE")
	void foraDoExpediente() throws Exception {
		criar("Ana", "ana@email.com", COLORACAO, "2026-12-15T17:00")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.erro").value("FORA_DO_EXPEDIENTE"));
	}

	@Test
	@DisplayName("RN04: Corte 10:00 ocupa; outro às 10:15 e Coloração às 09:00 dão 409; 10:30 é aceito")
	void conflitoDeHorario() throws Exception {
		criar("Ana", "ana@email.com", CORTE, "2026-12-15T10:00").andExpect(status().isCreated());

		criar("Bruno", "bruno@email.com", COLORACAO, "2026-12-15T09:00")
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.erro").value("HORARIO_INDISPONIVEL"));
		criar("Carla", "carla@email.com", CORTE, "2026-12-15T10:30")
				.andExpect(status().isCreated());

		assertThat(agendamentos.count()).isEqualTo(2);
	}

	// ---------------- RF03 ----------------

	@Test
	@DisplayName("RF03: GET por id e listagem com filtros de data e status")
	void consultar() throws Exception {
		criar("Ana", "ana@email.com", CORTE, "2026-12-15T10:00");
		long id = idDoUltimo();
		criar("Bruno", "bruno@email.com", CORTE, "2026-12-16T10:00");

		mvc.perform(get("/appointments/{id}", id))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.clienteNome").value("Ana"));
		mvc.perform(get("/appointments"))
				.andExpect(jsonPath("$.length()").value(2));
		mvc.perform(get("/appointments").param("data", "2026-12-16"))
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].clienteNome").value("Bruno"));
		mvc.perform(get("/appointments").param("status", "CANCELADO"))
				.andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	@DisplayName("RF03: id inexistente -> 404; status inválido no filtro -> 400")
	void consultarErros() throws Exception {
		mvc.perform(get("/appointments/{id}", 999))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.erro").value("AGENDAMENTO_NAO_ENCONTRADO"));
		mvc.perform(get("/appointments").param("status", "PENDENTE"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.erro").value("PARAMETRO_INVALIDO"));
	}

	// ---------------- RF04 ----------------

	@Test
	@DisplayName("RF04 + RN05 + RN06: cancela, não cancela de novo e libera o horário")
	void cancelarLiberaHorario() throws Exception {
		criar("Ana", "ana@email.com", CORTE, "2026-12-15T10:00");
		long id = idDoUltimo();

		mvc.perform(patch("/appointments/{id}/cancel", id))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELADO"))
				.andExpect(jsonPath("$.canceladoEm").value("2026-12-14T09:10:00"));

		mvc.perform(patch("/appointments/{id}/cancel", id))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.erro").value("AGENDAMENTO_JA_CANCELADO"))
				.andExpect(jsonPath("$.mensagem").value("Agendamento já cancelado"));

		mvc.perform(get("/appointments/availability").param("data", "2026-12-15").param("serviceId", "1"))
				.andExpect(jsonPath("$.horariosDisponiveis").value(hasItems("2026-12-15T10:00")));
		criar("Bruno", "bruno@email.com", CORTE, "2026-12-15T10:00")
				.andExpect(status().isCreated());

		// o cancelado continua no histórico
		assertThat(agendamentos.count()).isEqualTo(2);
	}

	@Test
	@DisplayName("RN05: cancelar id inexistente -> 404")
	void cancelarInexistente() throws Exception {
		mvc.perform(patch("/appointments/{id}/cancel", 999))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.erro").value("AGENDAMENTO_NAO_ENCONTRADO"));
	}

	// ---------------- RF05 ----------------

	@Test
	@DisplayName("RF05: horário ocupado some da disponibilidade, considerando a duração do serviço pedido")
	void disponibilidade() throws Exception {
		criar("Ana", "ana@email.com", CORTE, "2026-12-15T10:00");

		mvc.perform(get("/appointments/availability").param("data", "2026-12-15").param("serviceId", "4"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.servicoNome").value("Coloração"))
				.andExpect(jsonPath("$.duracaoMinutos").value(90))
				.andExpect(jsonPath("$.horariosDisponiveis").value(hasItems("2026-12-15T08:30", "2026-12-15T10:30")))
				.andExpect(jsonPath("$.horariosDisponiveis").value(not(hasItems("2026-12-15T09:00"))))
				.andExpect(jsonPath("$.horariosDisponiveis").value(not(hasItems("2026-12-15T10:00"))));
	}

	@Test
	@DisplayName("RF05: domingo -> lista vazia; data passada -> 400; parâmetro ausente -> 400")
	void disponibilidadeCasosEspeciais() throws Exception {
		mvc.perform(get("/appointments/availability").param("data", "2026-12-20").param("serviceId", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.horariosDisponiveis.length()").value(0));
		mvc.perform(get("/appointments/availability").param("data", "2026-12-13").param("serviceId", "1"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.erro").value("DATA_PASSADA"));
		mvc.perform(get("/appointments/availability").param("data", "2026-12-15"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.erro").value("PARAMETRO_OBRIGATORIO"));
	}

	// ------------------------------------------------------------------

	private ResultActions criar(String nome, String contato, long serviceId, String dataHora) throws Exception {
		return mvc.perform(post("/appointments").contentType(MediaType.APPLICATION_JSON).content("""
				{ "clienteNome": "%s", "clienteContato": "%s", "serviceId": %d, "dataHora": "%s" }
				""".formatted(nome, contato, serviceId, dataHora)));
	}

	/** Id do agendamento criado mais recentemente (consulta direta, sem depender da resposta). */
	private long idDoUltimo() throws Exception {
		String json = mvc.perform(get("/appointments")).andReturn().getResponse().getContentAsString();
		Number id = JsonPath.read(json, "$[-1].id");
		return id.longValue();
	}

}
