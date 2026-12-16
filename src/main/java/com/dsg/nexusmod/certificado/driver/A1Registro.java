package com.dsg.nexusmod.certificado.driver;

/**
 * Metadados de um certificado A1 importado. A senha nunca é persistida.
 */
public record A1Registro(long id, String nome, String arquivo, String tipo, String sha256, String criadoEm) {
}
