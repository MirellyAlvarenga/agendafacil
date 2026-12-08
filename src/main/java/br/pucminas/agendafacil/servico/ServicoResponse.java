package br.pucminas.agendafacil.servico;

import java.math.BigDecimal;

public record ServicoResponse(Long id, String nome, String descricao, BigDecimal preco, Integer duracaoMinutos) {

	public static ServicoResponse de(Servico s) {
		return new ServicoResponse(s.getId(), s.getNome(), s.getDescricao(), s.getPreco(), s.getDuracaoMinutos());
	}

}
