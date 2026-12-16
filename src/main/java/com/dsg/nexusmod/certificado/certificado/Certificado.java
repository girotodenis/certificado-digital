package com.dsg.nexusmod.certificado.certificado;

import java.io.StringWriter;
import java.math.BigInteger;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.cert.Certificate;
import java.security.cert.CertificateEncodingException;
import java.security.cert.CertificateParsingException;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.Base64;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import javax.security.auth.x500.X500Principal;

import org.bouncycastle.asn1.ASN1Encodable;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.ASN1Sequence;
import org.bouncycastle.asn1.ASN1String;
import org.bouncycastle.asn1.x500.AttributeTypeAndValue;
import org.bouncycastle.asn1.x500.RDN;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x500.style.BCStyle;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Representação de um certificado X.509 de um keystore, com metadados do
 * titular, emissor, validade e dados ICP-Brasil.
 */
public class Certificado {

	private static final Logger log = LoggerFactory.getLogger(Certificado.class);

	private final TipoKeyStore tipoKeyStore;
	private final X509Certificate certificate;
	private final String alias;
	private final PessoaInfo pessoa = new PessoaInfo();

	public Certificado(TipoKeyStore tipoKeyStore, String alias) {
		if (tipoKeyStore == null) {
			throw new CertificadoException("Keystore não informado.");
		}
		this.tipoKeyStore = tipoKeyStore;
		this.alias = alias;
		X509Certificate cert = tipoKeyStore.getCertificate(alias);
		if (cert == null) {
			throw new CertificadoException("Certificado não encontrado para o alias informado.");
		}
		this.certificate = cert;
		carregarDadosDePessoa();
	}

	public Certificado(X509Certificate certificate) {
		if (certificate == null) {
			throw new CertificadoException("Certificado não informado.");
		}
		this.tipoKeyStore = null;
		this.alias = null;
		this.certificate = certificate;
		carregarDadosDePessoa();
	}

	private void carregarDadosDePessoa() {
		try {
			Collection<List<?>> subjectAlternativeNames = certificate.getSubjectAlternativeNames();
			if (subjectAlternativeNames == null) {
				return;
			}
			for (List<?> item : subjectAlternativeNames) {
				if (item == null || item.size() < 2) {
					continue;
				}
				Object tipo = item.get(0);
				if (!(tipo instanceof Integer inteiro) || inteiro != 0) {
					continue;
				}
				Object valor = item.get(1);
				ASN1Sequence sequence = valor instanceof byte[] bytes
						? UtilBouncyCastle.extractSequence(bytes)
						: null;
				if (sequence == null || sequence.size() < 2) {
					continue;
				}
				ASN1Encodable primeiro = sequence.getObjectAt(0);
				String oid = primeiro instanceof ASN1ObjectIdentifier objectId
						? objectId.getId()
						: primeiro.toASN1Primitive().toString();
				String info = UtilBouncyCastle.convertDERtoString(sequence);
				pessoa.addOID(oid, info);
			}
		} catch (CertificateParsingException | RuntimeException e) {
			log.warn("Não foi possível extrair dados ICP-Brasil do certificado: {}", e.getMessage());
		}
	}

	public String getAlias() {
		return alias;
	}

	public TipoKeyStore getTipoKeyStore() {
		return tipoKeyStore;
	}

	public X509Certificate getCertificate() {
		return certificate;
	}

	public PrivateKey getPrivateKey() {
		return tipoKeyStore == null ? null : tipoKeyStore.getPrivateKey(alias);
	}

	public PublicKey getPublicKey() {
		return certificate.getPublicKey();
	}

	public Certificate[] getCertificateChain() {
		Certificate[] chain = tipoKeyStore == null ? null : tipoKeyStore.getCertificateChain(alias);
		if (chain == null || chain.length == 0) {
			return new Certificate[] { certificate };
		}
		return chain;
	}

	public boolean isValido() {
		return isValidoEm(Instant.now());
	}

	public boolean isValidoEm(Instant instante) {
		if (instante == null) {
			instante = Instant.now();
		}
		return !instante.isBefore(certificate.getNotBefore().toInstant())
				&& !instante.isAfter(certificate.getNotAfter().toInstant());
	}

	public Date validoDe() {
		return certificate.getNotBefore();
	}

	public Date validoAte() {
		return certificate.getNotAfter();
	}

	public Instant validoDeInstant() {
		return certificate.getNotBefore().toInstant();
	}

	public Instant validoAteInstant() {
		return certificate.getNotAfter().toInstant();
	}

	public String emitidoPara() {
		return extrairCN(certificate.getSubjectX500Principal());
	}

	public String emitidoPor() {
		return extrairCN(certificate.getIssuerX500Principal());
	}

	public String titularCompleto() {
		return certificate.getSubjectX500Principal().getName();
	}

	public String emissorCompleto() {
		return certificate.getIssuerX500Principal().getName();
	}

	public String serial() {
		BigInteger serial = certificate.getSerialNumber();
		return serial.toString(16).toUpperCase(Locale.ROOT);
	}

	public PessoaInfo pessoaInfo() {
		return pessoa;
	}

	private static String extrairCN(X500Principal principal) {
		if (principal == null) {
			return null;
		}
		try {
			X500Name name = X500Name.getInstance(principal.getEncoded());
			RDN[] rdns = name.getRDNs(BCStyle.CN);
			if (rdns != null && rdns.length > 0) {
				AttributeTypeAndValue first = rdns[0].getFirst();
				if (first != null) {
					ASN1Encodable value = first.getValue();
					if (value instanceof ASN1String string) {
						return string.getString();
					}
					return value.toString();
				}
			}
		} catch (RuntimeException e) {
			log.debug("Falha ao extrair CN do DN: {}", e.getMessage());
		}
		return principal.getName();
	}

	public String toPEMString() {
		try {
			StringWriter sw = new StringWriter();
			try (JcaPEMWriter writer = new JcaPEMWriter(sw)) {
				writer.writeObject(certificate);
			}
			return sw.toString();
		} catch (Exception e) {
			throw new CertificadoException("Não foi possível gerar o PEM do certificado.", e);
		}
	}

	public String getCadeiaCertificado() {
		try {
			return Base64.getMimeEncoder().encodeToString(certificate.getEncoded());
		} catch (CertificateEncodingException e) {
			throw new CertificadoException("Não foi possível codificar o certificado.", e);
		}
	}
}
