package br.pucminas.agendafacil.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Fonte única da "hora atual" da aplicação.
 *
 * Todo código que precisa do momento atual deve receber este Clock e usar
 * {@code LocalDateTime.now(clock)}. Nos testes (BDD e unitários) o bean é
 * substituído por um {@code Clock.fixed(...)}, o que torna determinísticas as
 * regras que dependem do tempo (RN03 - data passada, RF05 - horários de hoje).
 */
@Configuration(proxyBeanMethods = false)
public class ClockConfig {

	@Bean
	public Clock clock(@Value("${app.zone:America/Sao_Paulo}") String zone) {
		return Clock.system(ZoneId.of(zone));
	}

}
