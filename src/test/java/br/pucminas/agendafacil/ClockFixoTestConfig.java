package br.pucminas.agendafacil;

import java.time.Clock;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Substitui o Clock da aplicação pelo {@link ClockFixo} em testes que sobem o Spring. */
@TestConfiguration(proxyBeanMethods = false)
public class ClockFixoTestConfig {

	@Bean
	@Primary
	Clock clockFixo() {
		return ClockFixo.clock();
	}

}
