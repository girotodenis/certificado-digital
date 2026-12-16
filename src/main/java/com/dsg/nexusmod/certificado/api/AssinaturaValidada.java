package com.dsg.nexusmod.certificado.api;

import java.util.List;

/**
 * Resultado da validação de uma assinatura CMS.
 */
public record AssinaturaValidada(String formato, String algoritmo, boolean assinaturaValida,
		boolean conteudoCorresponde, String assinadoEm, boolean certificadoValidoNaAssinatura,
		boolean certificadoValidoAgora, Boolean cadeiaConfiavel, CertificadoInfo certificado,
		List<String> erros) {
}
