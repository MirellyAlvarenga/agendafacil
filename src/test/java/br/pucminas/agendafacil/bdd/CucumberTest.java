package br.pucminas.agendafacil.bdd;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PUBLISH_QUIET_PROPERTY_NAME;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectClasspathResource;
import org.junit.platform.suite.api.Suite;

/**
 * Executa os cenários BDD de src/test/resources/features junto com o "mvnw test".
 * Só os cenários BDD: ./mvnw test -Dtest=CucumberTest
 * <p>
 * Relatórios gerados (evidências do Desafio 1):
 * <ul>
 * <li>target/cucumber-reports/cucumber.html - relatório visual, para abrir no navegador</li>
 * <li>target/cucumber-reports/cucumber.txt - saída em texto de todos os cenários e passos</li>
 * <li>target/cucumber-reports/cucumber.json - formato para outras ferramentas</li>
 * </ul>
 */
@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("features")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "br.pucminas.agendafacil.bdd")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME,
		value = "pretty, summary, html:target/cucumber-reports/cucumber.html, json:target/cucumber-reports/cucumber.json, "
				+ "pretty:target/cucumber-reports/cucumber.txt")
@ConfigurationParameter(key = PLUGIN_PUBLISH_QUIET_PROPERTY_NAME, value = "true")
public class CucumberTest {
}
