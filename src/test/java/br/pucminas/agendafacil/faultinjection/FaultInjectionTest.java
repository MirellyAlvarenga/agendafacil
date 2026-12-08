package br.pucminas.agendafacil.faultinjection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;
import java.util.stream.Collectors;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.mockito.Mockito;
import org.mockito.invocation.InvocationOnMock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.zaxxer.hikari.HikariDataSource;

import br.pucminas.agendafacil.ClockFixoTestConfig;
import br.pucminas.agendafacil.TestcontainersConfiguration;
import br.pucminas.agendafacil.agendamento.Agendamento;
import br.pucminas.agendafacil.agendamento.AgendamentoRepository;
import br.pucminas.agendafacil.bdd.ApiCliente;
import br.pucminas.agendafacil.bdd.ApiCliente.Resposta;

/**
 * Desafio 2 - Fault Injection.
 * <p>
 * A aplicação sobe inteira (HTTP + PostgreSQL real via Testcontainers). O repositório de
 * agendamentos é envolvido por um spy do Mockito ({@link MockitoSpyBean}): sem falha injetada,
 * cada chamada vai para o repositório real; com falha, o spy lança exceções ou atrasa a resposta
 * no ponto escolhido.
 * <p>
 * A consistência dos dados é sempre conferida direto no banco, com {@link JdbcTemplate},
 * sem passar pelo spy.
 * <p>
 * Relógio fixo: segunda-feira, 14/12/2026, 09:10. Os agendamentos usam terça, 15/12/2026.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({ TestcontainersConfiguration.class, ClockFixoTestConfig.class })
@TestMethodOrder(MethodOrderer.MethodName.class)
class FaultInjectionTest {

	private static final Logger log = LoggerFactory.getLogger("FAULT-INJECTION");

	/** Observações de cada cenário, em texto, para servirem de evidência. */
	static final Path ARQUIVO_EVIDENCIAS = Path.of("target", "fault-injection", "evidencias.txt");

	static final long CORTE = 1L;
	static final String TERCA_10H = "2026-12-15T10:00";
	static final String MENSAGEM_ERRO_INTERNO =
			"Não foi possível processar a solicitação. Nenhuma alteração foi realizada.";

	@MockitoSpyBean
	AgendamentoRepository agendamentos;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	DataSource dataSource;

	@Value("${local.server.port}")
	int porta;

	ApiCliente api;

	@BeforeAll
	static void iniciarArquivoDeEvidencias() throws IOException {
		Files.createDirectories(ARQUIVO_EVIDENCIAS.getParent());
		Files.writeString(ARQUIVO_EVIDENCIAS,
				"Fault Injection - execução de " + LocalDateTime.now().withNano(0) + System.lineSeparator()
						+ System.lineSeparator(),
				StandardCharsets.UTF_8);
	}

	@BeforeEach
	void preparar() {
		api = new ApiCliente("http://localhost:" + porta);
		jdbc.update("DELETE FROM agendamento");
	}

	// ==================================================================
	// FI-01 - RF02: falha na persistência do agendamento
	// ==================================================================

	@Test
	@DisplayName("FI-01a: falha do banco ANTES do INSERT -> 500, nada gravado, horário continua livre, nova tentativa funciona")
	void fi01a_falhaAntesDeGravar() {
		// Injeção: a 1ª chamada a saveAndFlush lança erro de infraestrutura; as seguintes funcionam.
		doThrow(new DataAccessResourceFailureException("FI-01a: conexão com o banco perdida ao gravar"))
				.doAnswer(this::chamarReal)
				.when(agendamentos).saveAndFlush(any());

		Resposta falha = agendar("Ana Souza", TERCA_10H);
		evidencia("FI-01a", "resposta com falha injetada: " + falha);

		assertThat(falha.status()).isEqualTo(500);
		assertThat((String) falha.json("$.erro")).isEqualTo("ERRO_INTERNO");
		assertThat((String) falha.json("$.mensagem")).isEqualTo(MENSAGEM_ERRO_INTERNO);
		assertThat(falha.corpo()).doesNotContain("conexão com o banco", "Exception", "SQL");

		assertThat(totalNoBanco()).as("RN07: nada pode ficar gravado").isZero();
		assertThat(horariosLivres("2026-12-15")).as("horário continua livre").contains(TERCA_10H);
		evidencia("FI-01a", "agendamentos no banco após a falha: " + totalNoBanco());

		Resposta novaTentativa = agendar("Ana Souza", TERCA_10H);
		evidencia("FI-01a", "nova tentativa, sem falha: " + novaTentativa.status());
		assertThat(novaTentativa.status()).isEqualTo(201);
		assertThat(totalNoBanco()).isEqualTo(1);
	}

	@Test
	@DisplayName("FI-01b: falha DEPOIS do INSERT, antes do commit -> 500 e rollback completo (RN07)")
	void fi01b_falhaDepoisDoInsert() {
		List<Long> idsInseridos = new ArrayList<>();
		// Injeção: executa o saveAndFlush real (o INSERT vai para o banco dentro da transação)
		// e só então lança a falha, simulando um erro entre a gravação e o commit.
		doAnswer(inv -> {
			Agendamento salvo = (Agendamento) chamarReal(inv);
			idsInseridos.add(salvo.getId());
			throw new DataAccessResourceFailureException("FI-01b: falha após o INSERT, antes do commit");
		}).doAnswer(this::chamarReal)
				.when(agendamentos).saveAndFlush(any());

		Resposta falha = agendar("Ana Souza", TERCA_10H);
		evidencia("FI-01b", "INSERT executado com id " + idsInseridos + " e falha logo em seguida: " + falha);

		assertThat(idsInseridos).as("o INSERT chegou a acontecer").hasSize(1);
		assertThat(falha.status()).isEqualTo(500);
		assertThat(contar("SELECT count(*) FROM agendamento WHERE id = ?", idsInseridos.get(0)))
				.as("RN07: o registro inserido foi desfeito pelo rollback").isZero();
		assertThat(totalNoBanco()).isZero();
		assertThat(horariosLivres("2026-12-15")).contains(TERCA_10H);
		evidencia("FI-01b", "agendamentos no banco após o rollback: " + totalNoBanco());

		assertThat(agendar("Ana Souza", TERCA_10H).status()).isEqualTo(201);
	}

	// ==================================================================
	// FI-02 - RF04: falha ao atualizar o status no cancelamento
	// ==================================================================

	@Test
	@DisplayName("FI-02: falha ao gravar o cancelamento -> 500, agendamento continua CONFIRMADO e horário ocupado")
	void fi02_falhaAoCancelar() {
		long id = agendar("Ana Souza", TERCA_10H).<Number>json("$.id").longValue();

		// Injeção: a próxima gravação (a do cancelamento) falha; as seguintes funcionam.
		doThrow(new DataAccessResourceFailureException("FI-02: falha ao atualizar o status"))
				.doAnswer(this::chamarReal)
				.when(agendamentos).saveAndFlush(any());

		Resposta falha = api.patch("/appointments/" + id + "/cancel");
		evidencia("FI-02", "cancelamento com falha injetada: " + falha);

		assertThat(falha.status()).isEqualTo(500);
		assertThat((String) falha.json("$.erro")).isEqualTo("ERRO_INTERNO");

		// consistência: o objeto foi alterado em memória, mas nada disso chegou ao banco
		Map<String, Object> noBanco = jdbc.queryForMap(
				"SELECT status, cancelado_em FROM agendamento WHERE id = ?", id);
		evidencia("FI-02", "estado no banco após a falha: " + noBanco);
		assertThat(noBanco.get("status")).isEqualTo("CONFIRMADO");
		assertThat(noBanco.get("cancelado_em")).isNull();

		Resposta consulta = api.get("/appointments/" + id);
		assertThat((String) consulta.json("$.status")).as("a API também mostra CONFIRMADO").isEqualTo("CONFIRMADO");

		// RN06 não pode ter sido aplicada pela metade: o horário continua ocupado
		assertThat(horariosLivres("2026-12-15")).doesNotContain(TERCA_10H);
		assertThat(agendar("Bruno Lima", TERCA_10H).status()).isEqualTo(409);

		Resposta novaTentativa = api.patch("/appointments/" + id + "/cancel");
		evidencia("FI-02", "nova tentativa de cancelamento, sem falha: " + novaTentativa.status());
		assertThat(novaTentativa.status()).isEqualTo(200);
		assertThat(jdbc.queryForObject("SELECT status FROM agendamento WHERE id = ?", String.class, id))
				.isEqualTo("CANCELADO");
	}

	// ==================================================================
	// FI-03 - RF05: latência na consulta de horários ocupados
	// ==================================================================

	@Test
	@DisplayName("FI-03: consulta lenta (1 s) -> resposta correta, mas sem timeout e esgotando o pool de conexões")
	void fi03_latenciaNaDisponibilidade() throws Exception {
		final long atraso = 1000;
		agendar("Ana Souza", TERCA_10H);

		// Injeção: cada consulta dos horários ocupados demora 1 s a mais.
		doAnswer(inv -> {
			Thread.sleep(atraso);
			return chamarReal(inv);
		}).when(agendamentos).confirmadosEntre(any(), any());

		// (a) uma requisição isolada: o resultado continua correto, só que mais lento
		long inicio = System.nanoTime();
		Resposta r = api.get("/appointments/availability?data=2026-12-15&serviceId=" + CORTE);
		long ms = (System.nanoTime() - inicio) / 1_000_000;
		evidencia("FI-03", "requisição isolada: HTTP " + r.status() + " em " + ms + " ms");

		assertThat(r.status()).isEqualTo(200);
		List<String> livres = r.json("$.horariosDisponiveis");
		assertThat(livres).doesNotContain(TERCA_10H).contains("2026-12-15T10:30");
		assertThat(ms).isGreaterThanOrEqualTo(atraso);

		// (b) mais requisições simultâneas do que conexões no pool
		int pool = ((HikariDataSource) dataSource).getMaximumPoolSize();
		int simultaneas = pool + 5;
		List<long[]> resultados = emParalelo(simultaneas, i -> {
			long t0 = System.nanoTime();
			Resposta resp = api.get("/appointments/availability?data=2026-12-15&serviceId=" + CORTE);
			return new long[] { resp.status(), (System.nanoTime() - t0) / 1_000_000 };
		});

		long ok = resultados.stream().filter(x -> x[0] == 200).count();
		long maisRapida = resultados.stream().mapToLong(x -> x[1]).min().orElseThrow();
		long maisLenta = resultados.stream().mapToLong(x -> x[1]).max().orElseThrow();
		evidencia("FI-03", "%d requisições simultâneas, pool de %d conexões: %d com HTTP 200, mais rápida %d ms, mais lenta %d ms"
				.formatted(simultaneas, pool, ok, maisRapida, maisLenta));

		assertThat(ok).as("todas respondem corretamente").isEqualTo(simultaneas);
		assertThat(maisLenta)
				.as("as que não conseguiram conexão esperaram uma rodada inteira: ~2x o atraso")
				.isGreaterThanOrEqualTo((long) (atraso * 1.8));
	}

	// ==================================================================
	// FI-04 - RN04: latência na verificação de conflito (condição de corrida)
	// ==================================================================

	@Test
	@DisplayName("FI-04a: 20 pedidos simultâneos no mesmo horário COM a exclusion constraint -> só 1 gravado")
	void fi04a_concorrenciaComConstraint() throws Exception {
		alargarJanelaDaCorrida();

		Map<Integer, Long> statusHttp = vinteClientesNoMesmoHorario();
		long gravados = totalNoBanco();
		evidencia("FI-04a", "COM constraint -> respostas " + statusHttp + ", agendamentos gravados: " + gravados);

		assertThat(statusHttp).containsEntry(201, 1L).containsEntry(409, 19L);
		assertThat(gravados).as("RN04 preservada mesmo sob concorrência").isEqualTo(1);
	}

	@Test
	@DisplayName("FI-04b: mesmos 20 pedidos SEM a constraint -> vários gravados no mesmo horário (demonstra o defeito)")
	void fi04b_concorrenciaSemConstraint() throws Exception {
		jdbc.execute("ALTER TABLE agendamento DROP CONSTRAINT agendamento_sem_conflito_horario");
		try {
			alargarJanelaDaCorrida();

			Map<Integer, Long> statusHttp = vinteClientesNoMesmoHorario();
			long gravados = totalNoBanco();
			evidencia("FI-04b", "SEM constraint -> respostas " + statusHttp + ", agendamentos gravados: " + gravados);

			assertThat(gravados)
					.as("sem a constraint, a verificação da aplicação não impede gravações simultâneas")
					.isGreaterThan(1);
			assertThat(statusHttp.get(201)).isEqualTo(gravados);
		} finally {
			jdbc.update("DELETE FROM agendamento");
			jdbc.execute("""
					ALTER TABLE agendamento ADD CONSTRAINT agendamento_sem_conflito_horario
					    EXCLUDE USING gist (tsrange(data_hora, data_hora_fim, '[)') WITH &&)
					    WHERE (status = 'CONFIRMADO')
					""");
		}
	}

	/**
	 * Injeção: depois de verificar o conflito (consulta real), espera 300 ms antes de devolver.
	 * Isso alarga a janela entre "verifiquei que está livre" e "gravei", tornando a corrida
	 * reproduzível em vez de depender da sorte.
	 */
	private void alargarJanelaDaCorrida() {
		doAnswer(inv -> {
			Object resultado = chamarReal(inv);
			Thread.sleep(300);
			return resultado;
		}).when(agendamentos).existeConflito(any(), any());
	}

	private Map<Integer, Long> vinteClientesNoMesmoHorario() throws Exception {
		List<Integer> status = emParalelo(20, i -> agendar("Cliente " + i, TERCA_10H).status());
		return status.stream().collect(Collectors.groupingBy(s -> s, TreeMap::new, Collectors.counting()));
	}

	// ==================================================================
	// Apoio
	// ==================================================================

	/**
	 * Executa o método real do repositório. O spy de um repositório Spring Data (proxy JDK)
	 * delega ao bean original pela resposta padrão; chamá-la equivale ao "callRealMethod".
	 */
	private Object chamarReal(InvocationOnMock invocacao) throws Throwable {
		return Mockito.mockingDetails(agendamentos).getMockCreationSettings().getDefaultAnswer().answer(invocacao);
	}

	/** Dispara as tarefas ao mesmo tempo (todas esperam o mesmo sinal de largada). */
	private static <T> List<T> emParalelo(int quantidade, Function<Integer, T> tarefa) throws Exception {
		ExecutorService executor = Executors.newFixedThreadPool(quantidade);
		try {
			CountDownLatch largada = new CountDownLatch(1);
			List<Future<T>> futuros = new ArrayList<>();
			for (int i = 0; i < quantidade; i++) {
				int n = i;
				futuros.add(executor.submit(() -> {
					largada.await();
					return tarefa.apply(n);
				}));
			}
			largada.countDown();
			List<T> resultados = new ArrayList<>();
			for (Future<T> f : futuros) {
				resultados.add(f.get());
			}
			return resultados;
		} finally {
			executor.shutdownNow();
		}
	}

	private Resposta agendar(String cliente, String dataHora) {
		return api.post("/appointments", """
				{ "clienteNome": "%s", "clienteContato": "cliente@email.com", "serviceId": %d, "dataHora": "%s" }
				""".formatted(cliente, CORTE, dataHora));
	}

	private List<String> horariosLivres(String data) {
		return api.get("/appointments/availability?data=" + data + "&serviceId=" + CORTE).json("$.horariosDisponiveis");
	}

	private long totalNoBanco() {
		return contar("SELECT count(*) FROM agendamento");
	}

	private long contar(String sql, Object... args) {
		Long n = jdbc.queryForObject(sql, Long.class, args);
		return n == null ? 0 : n;
	}

	/** Registra a observação no log e no arquivo de evidências (UTF-8). */
	private static void evidencia(String cenario, String mensagem) {
		log.info("[{}] {}", cenario, mensagem);
		try {
			Files.writeString(ARQUIVO_EVIDENCIAS, "[" + cenario + "] " + mensagem + System.lineSeparator(),
					StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

}
