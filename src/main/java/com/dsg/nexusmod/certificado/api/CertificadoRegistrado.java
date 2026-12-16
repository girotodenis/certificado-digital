package com.dsg.nexusmod.certificado.api;

/**
 * Certificado ou dispositivo registrado no plugin.
 */
public record CertificadoRegistrado(String id, String tipo, String nome, String descricao,
		boolean requerCredencial) {
}
