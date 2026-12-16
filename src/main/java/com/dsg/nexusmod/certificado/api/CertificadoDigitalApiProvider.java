package com.dsg.nexusmod.certificado.api;

import java.util.Optional;

/**
 * Ponto de acesso à API do plugin para consumidores que declararem
 * {@code plugin.dependencies=certificado-digital@>=1.0.0}. A instância é
 * registrada no carregamento do plugin e removida no descarte/unload.
 */
public final class CertificadoDigitalApiProvider {

	private static volatile CertificadoDigitalApi current;

	private CertificadoDigitalApiProvider() {
	}

	public static void register(CertificadoDigitalApi api) {
		current = api;
	}

	public static void unregister(CertificadoDigitalApi expected) {
		if (expected == null || current == expected) {
			current = null;
		}
	}

	public static Optional<CertificadoDigitalApi> get() {
		return Optional.ofNullable(current);
	}
}
