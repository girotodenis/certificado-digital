package com.dsg.nexusmod.certificado.certificado;

import com.dsg.nexusmod.certificado.api.CertificadoInfo;

/**
 * Certificado disponível em um keystore, com alias e metadados públicos.
 */
public record CertificadoListado(String alias, CertificadoInfo info) {
}
