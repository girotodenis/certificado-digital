package com.dsg.nexusmod.certificado.support;

import java.io.OutputStream;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.DEROctetString;
import org.bouncycastle.asn1.DERSequence;
import org.bouncycastle.asn1.DERTaggedObject;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

import com.dsg.nexusmod.certificado.certificado.PessoaInfo;

/**
 * Gera certificados autoassinados e keystores temporários para testes.
 */
public final class CertificadoTestFactory {

	public static final char[] SENHA = "senha-teste".toCharArray();
	public static final String ALIAS = "titular";

	private CertificadoTestFactory() {
	}

	public record CertificadoGerado(KeyPair keyPair, X509Certificate certificate) {
	}

	public record CadeiaGerada(KeyPair leafKeyPair, X509Certificate leaf, X509Certificate ca) {
	}

	public static CertificadoGerado gerarCertificado(String cn, String cpf, Instant notBefore, Instant notAfter) {
		try {
			KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
			generator.initialize(2048);
			KeyPair keyPair = generator.generateKeyPair();
			X500Name name = new X500Name("CN=" + cn + ", O=DSG, C=BR");
			JcaX509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
					name,
					BigInteger.valueOf(Math.abs(System.nanoTime()) + 1),
					Date.from(notBefore),
					Date.from(notAfter),
					name,
					keyPair.getPublic());
			builder.addExtension(Extension.basicConstraints, true, new BasicConstraints(false));
			adicionarDadosPessoa(builder, cpf);
			ContentSigner signer = new JcaContentSignerBuilder("SHA256withRSA").build(keyPair.getPrivate());
			X509CertificateHolder holder = builder.build(signer);
			X509Certificate cert = new JcaX509CertificateConverter().getCertificate(holder);
			return new CertificadoGerado(keyPair, cert);
		} catch (Exception e) {
			throw new IllegalStateException("Falha ao gerar certificado de teste", e);
		}
	}

	public static CadeiaGerada gerarCadeia(String cnTitular, String cpf) {
		try {
			Instant agora = Instant.now();
			KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
			generator.initialize(2048);
			KeyPair caKeyPair = generator.generateKeyPair();
			KeyPair leafKeyPair = generator.generateKeyPair();
			X500Name caName = new X500Name("CN=AC Teste, O=DSG, C=BR");
			X500Name leafName = new X500Name("CN=" + cnTitular + ", O=DSG, C=BR");
			JcaX509v3CertificateBuilder caBuilder = new JcaX509v3CertificateBuilder(
					caName,
					BigInteger.valueOf(Math.abs(System.nanoTime()) + 1),
					Date.from(agora.minus(1, ChronoUnit.DAYS)),
					Date.from(agora.plus(730, ChronoUnit.DAYS)),
					caName,
					caKeyPair.getPublic());
			caBuilder.addExtension(Extension.basicConstraints, true, new BasicConstraints(true));
			ContentSigner caSigner = new JcaContentSignerBuilder("SHA256withRSA").build(caKeyPair.getPrivate());
			X509Certificate caCert = new JcaX509CertificateConverter()
					.getCertificate(caBuilder.build(caSigner));

			JcaX509v3CertificateBuilder leafBuilder = new JcaX509v3CertificateBuilder(
					caName,
					BigInteger.valueOf(Math.abs(System.nanoTime()) + 2),
					Date.from(agora.minus(1, ChronoUnit.DAYS)),
					Date.from(agora.plus(365, ChronoUnit.DAYS)),
					leafName,
					leafKeyPair.getPublic());
			leafBuilder.addExtension(Extension.basicConstraints, true, new BasicConstraints(false));
			adicionarDadosPessoa(leafBuilder, cpf);
			ContentSigner leafSigner = new JcaContentSignerBuilder("SHA256withRSA").build(caKeyPair.getPrivate());
			X509Certificate leafCert = new JcaX509CertificateConverter()
					.getCertificate(leafBuilder.build(leafSigner));
			return new CadeiaGerada(leafKeyPair, leafCert, caCert);
		} catch (Exception e) {
			throw new IllegalStateException("Falha ao gerar cadeia de teste", e);
		}
	}

	private static void adicionarDadosPessoa(JcaX509v3CertificateBuilder builder, String cpf) throws Exception {
		if (cpf == null) {
			return;
		}
		String info = "01012000" + cpf + "12345678901" + "12345" + "SSP/SP";
		DERSequence otherName = new DERSequence(new org.bouncycastle.asn1.ASN1Encodable[] {
				new ASN1ObjectIdentifier(PessoaInfo.OID_DADOS_PF),
				new DERTaggedObject(true, 0,
						new DEROctetString(info.getBytes(java.nio.charset.StandardCharsets.UTF_8))),
		});
		GeneralName generalName = new GeneralName(GeneralName.otherName, otherName);
		builder.addExtension(Extension.subjectAlternativeName, false, new GeneralNames(generalName));
	}

	public static CertificadoGerado gerarCertificadoValido(String cn, String cpf) {
		Instant agora = Instant.now();
		return gerarCertificado(cn, cpf, agora.minus(1, ChronoUnit.DAYS), agora.plus(365, ChronoUnit.DAYS));
	}

	public static CertificadoGerado gerarCertificadoVencido(String cn, String cpf) {
		Instant agora = Instant.now();
		return gerarCertificado(cn, cpf, agora.minus(30, ChronoUnit.DAYS), agora.minus(1, ChronoUnit.DAYS));
	}

	public static Path gravarKeystore(Path arquivo, String tipo, CertificadoGerado gerado, char[] senha)
			throws Exception {
		KeyStore keyStore = KeyStore.getInstance(tipo);
		keyStore.load(null, null);
		keyStore.setKeyEntry(ALIAS, gerado.keyPair().getPrivate(), senha,
				new java.security.cert.Certificate[] { gerado.certificate() });
		if (arquivo.getParent() != null) {
			Files.createDirectories(arquivo.getParent());
		}
		try (OutputStream out = Files.newOutputStream(arquivo)) {
			keyStore.store(out, senha);
		}
		return arquivo;
	}

	public static Path gravarKeystoreCadeia(Path arquivo, String tipo, CadeiaGerada cadeia, char[] senha)
			throws Exception {
		KeyStore keyStore = KeyStore.getInstance(tipo);
		keyStore.load(null, null);
		keyStore.setKeyEntry(ALIAS, cadeia.leafKeyPair().getPrivate(), senha,
				new java.security.cert.Certificate[] { cadeia.leaf(), cadeia.ca() });
		if (arquivo.getParent() != null) {
			Files.createDirectories(arquivo.getParent());
		}
		try (OutputStream out = Files.newOutputStream(arquivo)) {
			keyStore.store(out, senha);
		}
		return arquivo;
	}

	public static Path gravarTruststore(Path arquivo, String tipo, X509Certificate certificado, char[] senha)
			throws Exception {
		KeyStore keyStore = KeyStore.getInstance(tipo);
		keyStore.load(null, null);
		keyStore.setCertificateEntry("trust", certificado);
		if (arquivo.getParent() != null) {
			Files.createDirectories(arquivo.getParent());
		}
		try (OutputStream out = Files.newOutputStream(arquivo)) {
			keyStore.store(out, senha);
		}
		return arquivo;
	}
}
