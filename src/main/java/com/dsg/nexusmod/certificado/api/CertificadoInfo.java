package com.dsg.nexusmod.certificado.api;

/**
 * Metadados públicos de um certificado, sem chave privada nem segredos.
 */
public record CertificadoInfo(String id, String tipo, String titular, String emissor, String serial,
		String validoDe, String validoAte, boolean valido, PessoaDto pessoa) {
}
