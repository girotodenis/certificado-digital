package com.dsg.nexusmod.certificado.certificado;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.Key;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.Arrays;

/**
 * Certificado A1 em arquivo PKCS#12/PFX ou JKS.
 */
public class A1KeyStore implements TipoKeyStore {

	public static final String TIPO_PKCS12 = "PKCS12";
	public static final String TIPO_JKS = "JKS";

	private final Path arquivo;
	private final String tipo;
	private KeyStore keyStore;
	private char[] senha;

	public A1KeyStore(Path arquivo, String tipo) {
		if (arquivo == null) {
			throw new CertificadoException("Arquivo do certificado A1 não informado.");
		}
		this.arquivo = arquivo;
		this.tipo = tipo == null || tipo.isBlank() ? TIPO_PKCS12 : tipo;
	}

	/**
	 * Detecta o tipo do arquivo A1 pela assinatura binária (JKS ou PKCS#12).
	 */
	public static String detectarTipo(Path arquivo) {
		if (arquivo == null || !Files.isRegularFile(arquivo)) {
			throw new CertificadoException("Arquivo do certificado A1 não encontrado.");
		}
		try (InputStream in = Files.newInputStream(arquivo)) {
			byte[] header = in.readNBytes(4);
			if (header.length == 4
					&& (header[0] & 0xFF) == 0xFE
					&& (header[1] & 0xFF) == 0xED
					&& (header[2] & 0xFF) == 0xFE
					&& (header[3] & 0xFF) == 0xED) {
				return TIPO_JKS;
			}
			return TIPO_PKCS12;
		} catch (IOException e) {
			throw new CertificadoException("Não foi possível ler o arquivo do certificado A1.", e);
		}
	}

	public Path getArquivo() {
		return arquivo;
	}

	public String getTipo() {
		return tipo;
	}

	@Override
	public void load(char[] senha) {
		try (InputStream in = Files.newInputStream(arquivo)) {
			KeyStore ks = KeyStore.getInstance(tipo);
			ks.load(in, senha);
			this.keyStore = ks;
			this.senha = senha == null ? null : senha.clone();
		} catch (IOException | java.security.GeneralSecurityException e) {
			throw new CertificadoException("Não foi possível abrir o certificado A1. Verifique a senha e o arquivo.", e);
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
			throw new CertificadoException("Não foi possível ler o certificado do arquivo A1.", e);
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
			Key key = ks.getKey(alias, senha);
			return key instanceof PrivateKey privateKey ? privateKey : null;
		} catch (java.security.GeneralSecurityException e) {
			throw new CertificadoException("Não foi possível recuperar a chave privada do certificado A1.", e);
		}
	}

	private KeyStore exigirCarregado() {
		if (keyStore == null) {
			throw new CertificadoException("O certificado A1 ainda não foi carregado.");
		}
		return keyStore;
	}

	@Override
	public void close() {
		if (senha != null) {
			Arrays.fill(senha, '\0');
			senha = null;
		}
		keyStore = null;
	}
}
