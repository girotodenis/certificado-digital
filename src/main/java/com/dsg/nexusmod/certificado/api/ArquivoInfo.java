package com.dsg.nexusmod.certificado.api;

/**
 * Metadados e hashes do arquivo assinado/validado.
 */
public record ArquivoInfo(String nome, long tamanhoBytes, String sha256, String sha512, String modificadoEm) {
}
