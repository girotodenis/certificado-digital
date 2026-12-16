package com.dsg.nexusmod.certificado.certificado;

/**
 * Exceção de domínio do módulo de certificados digitais.
 */
public class CertificadoException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public CertificadoException(String message) {
		super(message);
	}

	public CertificadoException(String message, Throwable cause) {
		super(message, cause);
	}
}
