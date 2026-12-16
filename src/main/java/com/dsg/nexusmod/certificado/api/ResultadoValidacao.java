package com.dsg.nexusmod.certificado.api;

import java.util.List;

/**
 * Resultado da validação de assinatura anexada ou destacada.
 */
public record ResultadoValidacao(boolean valido, String tipo, ArquivoInfo arquivo,
		List<AssinaturaValidada> assinaturas, List<String> erros) {

	public static ResultadoValidacao erro(String tipo, ArquivoInfo arquivo, String mensagem) {
		return new ResultadoValidacao(false, tipo, arquivo, List.of(),
				List.of(mensagem == null ? "Falha ao validar a assinatura." : mensagem));
	}
}
