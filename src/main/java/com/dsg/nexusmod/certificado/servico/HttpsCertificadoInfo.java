package com.dsg.nexusmod.certificado.servico;

import java.util.List;

/**
 * Metadados públicos do certificado TLS em uso pelo serviço REST.
 */
public record HttpsCertificadoInfo(String subject, String issuer, String validoDe, String validoAte, boolean valido,
		long diasRestantes, String fingerprintSha256, List<String> sans, String algoritmoChave) {

	public HttpsCertificadoInfo {
		sans = sans == null ? List.of() : List.copyOf(sans);
	}

	public boolean expirando() {
		return valido && diasRestantes <= 30;
	}
}
