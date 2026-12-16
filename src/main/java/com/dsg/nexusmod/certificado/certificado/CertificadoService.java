package com.dsg.nexusmod.certificado.certificado;

import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Lista certificados X.509 de um keystore carregado.
 */
public class CertificadoService {

	private static final Logger log = LoggerFactory.getLogger(CertificadoService.class);

	public List<Certificado> certificados(TipoKeyStore tipoKeyStore) {
		return certificados(tipoKeyStore, true);
	}

	public List<Certificado> certificados(TipoKeyStore tipoKeyStore, boolean apenasComChavePrivada) {
		List<Certificado> lista = new ArrayList<>();
		if (tipoKeyStore == null) {
			return lista;
		}
		KeyStore keyStore = tipoKeyStore.getKeyStore();
		if (keyStore == null) {
			return lista;
		}
		try {
			Enumeration<String> aliases = keyStore.aliases();
			while (aliases.hasMoreElements()) {
				String alias = aliases.nextElement();
				try {
					if (apenasComChavePrivada && !keyStore.isKeyEntry(alias)) {
						continue;
					}
					X509Certificate cert = tipoKeyStore.getCertificate(alias);
					if (cert == null) {
						continue;
					}
					lista.add(new Certificado(tipoKeyStore, alias));
				} catch (CertificadoException e) {
					log.warn("Certificado ignorado no alias {}: {}", alias, e.getMessage());
				}
			}
		} catch (KeyStoreException e) {
			throw new CertificadoException("Não foi possível listar os certificados do keystore.", e);
		}
		return lista;
	}
}
