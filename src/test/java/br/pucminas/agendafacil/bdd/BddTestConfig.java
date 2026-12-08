package br.pucminas.agendafacil.bdd;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import br.pucminas.agendafacil.ClockFixo;
import io.cucumber.spring.ScenarioScope;

@TestConfiguration(proxyBeanMethods = false)
public class BddTestConfig {

	/** Substitui o Clock da aplicação. O passo "Dado que o momento atual é ..." o ajusta. */
	@Bean
	@Primary
	RelogioControlado relogioControlado() {
		return new RelogioControlado(ClockFixo.AGORA, ClockFixo.ZONA);
	}

	/** Estado compartilhado entre as classes de passos; um novo a cada cenário. */
	@Bean
	@ScenarioScope
	ContextoCenario contextoCenario(@Value("${local.server.port}") int porta) {
		return new ContextoCenario(new ApiCliente("http://localhost:" + porta));
	}

}
