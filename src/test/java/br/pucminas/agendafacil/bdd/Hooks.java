package br.pucminas.agendafacil.bdd;

import org.springframework.beans.factory.annotation.Autowired;

import br.pucminas.agendafacil.ClockFixo;
import br.pucminas.agendafacil.agendamento.AgendamentoRepository;
import io.cucumber.java.Before;

/** Cada cenário começa com o banco sem agendamentos e o relógio no "agora" padrão. */
public class Hooks {

	@Autowired
	AgendamentoRepository agendamentos;

	@Autowired
	RelogioControlado relogio;

	@Before
	public void prepararCenario() {
		agendamentos.deleteAll();
		relogio.ajustarPara(ClockFixo.AGORA);
	}

}
