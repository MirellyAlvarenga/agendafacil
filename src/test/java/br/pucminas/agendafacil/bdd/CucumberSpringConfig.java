package br.pucminas.agendafacil.bdd;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;

import br.pucminas.agendafacil.TestcontainersConfiguration;
import io.cucumber.spring.CucumberContextConfiguration;

/**
 * Sobe a aplicação inteira em uma porta aleatória, com PostgreSQL real (Testcontainers).
 * Os cenários conversam com a API por HTTP, como um cliente de verdade faria.
 */
@CucumberContextConfiguration
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({ TestcontainersConfiguration.class, BddTestConfig.class })
public class CucumberSpringConfig {
}
