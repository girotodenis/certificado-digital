package com.dsg.nexusmod.certificado.api;

import java.util.List;

/**
 * Resultado da operação de assinatura digital.
 */
public record ResultadoAssinatura(boolean ok, String geradoEm, ArquivoInfo arquivo,
		CertificadoInfo certificado, List<AssinaturaGerada> assinaturas, List<String> erros) {

	public static ResultadoAssinatura erro(String geradoEm, ArquivoInfo arquivo, String mensagem) {
		return new ResultadoAssinatura(false, geradoEm, arquivo, null, List.of(),
				List.of(mensagem == null ? "Falha ao assinar o arquivo." : mensagem));
	}
}
