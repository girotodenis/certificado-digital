package com.dsg.nexusmod.certificado.api;

/**
 * Assinatura CMS gerada.
 */
public record AssinaturaGerada(String formato, String tipo, String algoritmo, String arquivo,
		long tamanhoBytes, String sha256, boolean incluiCadeia, String base64, String caminho) {
}
