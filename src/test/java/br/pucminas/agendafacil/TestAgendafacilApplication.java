package br.pucminas.agendafacil;

import org.springframework.boot.SpringApplication;

public class TestAgendafacilApplication {

	public static void main(String[] args) {
		SpringApplication.from(AgendafacilApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
