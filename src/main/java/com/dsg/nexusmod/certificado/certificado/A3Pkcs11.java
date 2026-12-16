package com.dsg.nexusmod.certificado.certificado;

import java.nio.file.Path;
import java.security.Key;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.Security;
import java.security.cert.X509Certificate;

/**
 * Certificado A3 acessado por um driver PKCS#11 configurado em arquivo do
 * próprio plugin.
 */
public class A3Pkcs11 implements TipoKeyStore {

	private final Path configPath;
	private Provider provider;
	private String providerName;
	private KeyStore keyStore;

	public A3Pkcs11(Path configPath) {
		if (configPath == null) {
			throw new CertificadoException("Arquivo de configuração PKCS#11 não informado.");
		}
		this.configPath = configPath;
	}

	@Override
	public void load(char[] pin) {
		Provider base = Security.getProvider("SunPKCS11");
		if (base == null) {
			throw new CertificadoException("O provedor SunPKCS11 não está disponível nesta JVM.");
		}
		Provider configured;
		try {
			configured = base.configure(configPath.toString());
		} catch (RuntimeException e) {
			throw new CertificadoException("Não foi possível configurar o provedor PKCS#11.", e);
		}
		String nome = configured.getName();
		Provider anterior = Security.getProvider(nome);
		if (anterior != null) {
			Security.removeProvider(nome);
		}
		Security.addProvider(configured);
		this.provider = configured;
		this.providerName = nome;
		try {
			KeyStore ks = KeyStore.getInstance("PKCS11", configured);
			ks.load(null, pin);
			this.keyStore = ks;
		} catch (Exception e) {
			removerProvider();
			throw new CertificadoException("Não foi possível abrir o token A3. Verifique o driver PKCS#11 e o PIN.", e);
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
			throw new CertificadoException("Não foi possível ler o certificado do token A3.", e);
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
			throw new CertificadoException("Não foi possível recuperar a chave privada do token A3.", e);
		}
	}

	private KeyStore exigirCarregado() {
		if (keyStore == null) {
			throw new CertificadoException("O token A3 ainda não foi carregado.");
		}
		return keyStore;
	}

	public String getProviderName() {
		return providerName;
	}

	@Override
	public void close() {
		keyStore = null;
		removerProvider();
	}

	private void removerProvider() {
		if (providerName != null) {
			Security.removeProvider(providerName);
			providerName = null;
		}
		provider = null;
	}
}
