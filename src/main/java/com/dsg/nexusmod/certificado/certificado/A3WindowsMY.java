package com.dsg.nexusmod.certificado.certificado;

import java.security.Key;
import java.security.KeyStore;
import java.security.NoSuchProviderException;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;

/**
 * Certificados do repositório pessoal do Windows (Windows-MY via SunMSCAPI).
 */
public class A3WindowsMY implements TipoKeyStore {

	public static final String MS_PROVIDER = "SunMSCAPI";
	public static final String MS_TYPE = "Windows-MY";

	private KeyStore keyStore;

	@Override
	public void load(char[] senha) {
		try {
			KeyStore ks = KeyStore.getInstance(MS_TYPE, MS_PROVIDER);
			ks.load(null, null);
			this.keyStore = ks;
		} catch (NoSuchProviderException e) {
			throw new CertificadoException("O repositório Windows-MY está disponível apenas no Microsoft Windows.", e);
		} catch (Exception e) {
			throw new CertificadoException("Não foi possível acessar o repositório de certificados do Windows.", e);
		}
	}

	@Override
	public KeyStore getKeyStore() {
		return keyStore;
	}

	@Override
	public X509Certificate getCertificate(String alias) {
		KeyStore ks = exigirCarregado();
		if (alias == null) {
			return null;
		}
		try {
			java.security.cert.Certificate cert = ks.getCertificate(alias);
			return cert instanceof X509Certificate x509 ? x509 : null;
		} catch (java.security.KeyStoreException e) {
			throw new CertificadoException("Não foi possível ler o certificado do repositório Windows.", e);
		}
	}

	@Override
	public PrivateKey getPrivateKey(String alias) {
		KeyStore ks = exigirCarregado();
		if (alias == null) {
			return null;
		}
		try {
			if (!ks.isKeyEntry(alias)) {
				return null;
			}
			Key key = ks.getKey(alias, null);
			return key instanceof PrivateKey privateKey ? privateKey : null;
		} catch (java.security.GeneralSecurityException e) {
			throw new CertificadoException("Não foi possível recuperar a chave privada do repositório Windows.", e);
		}
	}

	private KeyStore exigirCarregado() {
		if (keyStore == null) {
			throw new CertificadoException("O repositório Windows-MY ainda não foi carregado.");
		}
		return keyStore;
	}

	@Override
	public void close() {
		keyStore = null;
	}
}
