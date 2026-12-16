package com.dsg.nexusmod.certificado.assinatura;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.dsg.nexusmod.certificado.api.AssinaturaGerada;
import com.dsg.nexusmod.certificado.api.ResultadoAssinatura;
import com.dsg.nexusmod.certificado.api.TipoAssinatura;

/**
 * Resultado da assinatura com os bytes CMS para a UI gravar em arquivo.
 */
public record ResultadoOperacaoAssinatura(ResultadoAssinatura resultado,
		List<AssinaturaGeradaBytes> assinaturas) {

	public Optional<byte[]> bytes(TipoAssinatura tipo) {
		return assinaturas.stream()
				.filter(item -> item.tipo() == tipo)
				.map(AssinaturaGeradaBytes::bytes)
				.findFirst();
	}

	public ResultadoAssinatura resultadoComCaminhos(String caminhoAnexada, String caminhoDestacada) {
		List<AssinaturaGerada> atualizadas = new ArrayList<>();
		for (AssinaturaGerada item : resultado.assinaturas()) {
			String caminho = item.caminho();
			if (TipoAssinatura.ATTACHED.name().equals(item.tipo()) && caminhoAnexada != null) {
				caminho = caminhoAnexada;
			} else if (TipoAssinatura.DETACHED.name().equals(item.tipo()) && caminhoDestacada != null) {
				caminho = caminhoDestacada;
			}
			atualizadas.add(new AssinaturaGerada(item.formato(), item.tipo(), item.algoritmo(), item.arquivo(),
					item.tamanhoBytes(), item.sha256(), item.incluiCadeia(), item.base64(), caminho));
		}
		return new ResultadoAssinatura(resultado.ok(), resultado.geradoEm(), resultado.arquivo(),
				resultado.certificado(), atualizadas, resultado.erros());
	}
}
