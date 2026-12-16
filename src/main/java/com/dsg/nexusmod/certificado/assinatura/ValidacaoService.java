package com.dsg.nexusmod.certificado.assinatura;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.cert.CertPath;
import java.security.cert.CertPathValidator;
import java.security.InvalidAlgorithmParameterException;
import java.security.cert.CertPathValidatorException;
import java.security.cert.CertificateFactory;
import java.security.cert.PKIXParameters;
import java.security.cert.TrustAnchor;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.bouncycastle.asn1.ASN1Encodable;
import org.bouncycastle.asn1.ASN1GeneralizedTime;
import org.bouncycastle.asn1.ASN1Set;
import org.bouncycastle.asn1.ASN1UTCTime;
import org.bouncycastle.asn1.cms.Attribute;
import org.bouncycastle.asn1.cms.AttributeTable;
import org.bouncycastle.asn1.cms.Time;
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cms.CMSException;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.CMSTypedData;
import org.bouncycastle.cms.SignerInformation;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.bouncycastle.operator.DigestCalculator;
import org.bouncycastle.operator.DigestCalculatorProvider;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;
import org.bouncycastle.util.Selector;
import org.bouncycastle.util.Store;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.certificado.api.ArquivoInfo;
import com.dsg.nexusmod.certificado.api.AssinaturaValidada;
import com.dsg.nexusmod.certificado.api.CertificadoInfo;
import com.dsg.nexusmod.certificado.api.ResultadoValidacao;
import com.dsg.nexusmod.certificado.api.TipoAssinatura;
import com.dsg.nexusmod.certificado.certificado.A1KeyStore;
import com.dsg.nexusmod.certificado.certificado.Certificado;
import com.dsg.nexusmod.certificado.certificado.CertificadoException;
import com.dsg.nexusmod.certificado.certificado.CertificadoInfoMapper;
import com.dsg.nexusmod.certificado.settings.CertificadoSettings;
import com.dsg.nexusmod.certificado.util.AlgoritmoNomes;
import com.dsg.nexusmod.certificado.util.Hashes;

/**
 * Validação de assinaturas CMS/PKCS#7 anexadas e destacadas.
 */
public class ValidacaoService {

	private static final Logger log = LoggerFactory.getLogger(ValidacaoService.class);

	private final CertificadoSettings settings;

	public ValidacaoService(CertificadoSettings settings) {
		this.settings = settings == null ? new CertificadoSettings(null) : settings;
	}

	public ResultadoValidacao validar(byte[] conteudoOriginal, byte[] assinaturaBytes, TipoAssinatura tipo) {
		return validar(conteudoOriginal, assinaturaBytes, tipo, null);
	}

	public ResultadoValidacao validar(byte[] conteudoOriginal, byte[] assinaturaBytes, TipoAssinatura tipo,
			String nomeArquivo) {
		if (assinaturaBytes == null || assinaturaBytes.length == 0) {
			return ResultadoValidacao.erro(tipo == null ? null : tipo.name(), null, "Assinatura não informada.");
		}
		TipoAssinatura tipoFinal = tipo;
		if (tipoFinal == null) {
			try {
				CMSSignedData probe = new CMSSignedData(assinaturaBytes);
				CMSTypedData signedContent = probe.getSignedContent();
				tipoFinal = signedContent != null && signedContent.getContent() != null
						? TipoAssinatura.ATTACHED
						: TipoAssinatura.DETACHED;
			} catch (CMSException e) {
				return ResultadoValidacao.erro(null, null, "Assinatura CMS inválida.");
			}
		}

		byte[] conteudo;
		CMSSignedData signedData;
		try {
			if (tipoFinal == TipoAssinatura.ATTACHED) {
				signedData = new CMSSignedData(assinaturaBytes);
				CMSTypedData signedContent = signedData.getSignedContent();
				if (signedContent == null) {
					return ResultadoValidacao.erro(tipoFinal.name(), null,
							"Assinatura anexada não contém conteúdo encapsulado.");
				}
				ByteArrayOutputStream out = new ByteArrayOutputStream();
				signedContent.write(out);
				conteudo = out.toByteArray();
			} else {
				if (conteudoOriginal == null) {
					return ResultadoValidacao.erro(tipoFinal.name(), null,
							"Arquivo original é obrigatório para validar assinatura destacada.");
				}
				conteudo = conteudoOriginal;
				signedData = new CMSSignedData(new CMSProcessableByteArray(conteudo), assinaturaBytes);
			}
		} catch (CMSException | java.io.IOException e) {
			return ResultadoValidacao.erro(tipoFinal.name(), null, "Não foi possível ler a assinatura CMS.");
		}

		ArquivoInfo arquivoInfo = Hashes.arquivoInfo(conteudo, nomeArquivo, null);
		Store<X509CertificateHolder> certStore = signedData.getCertificates();
		Collection<SignerInformation> signers = signedData.getSignerInfos().getSigners();
		List<AssinaturaValidada> assinaturas = new ArrayList<>();
		List<String> errosGerais = new ArrayList<>();
		boolean todasValidas = !signers.isEmpty();
		if (signers.isEmpty()) {
			errosGerais.add("A assinatura não contém signatários.");
		}

		Instant agora = Instant.now();
		int indice = 0;
		for (SignerInformation signer : signers) {
			indice++;
			List<String> erros = new ArrayList<>();
			boolean assinaturaValida = false;
			boolean conteudoCorresponde = false;
			X509Certificate x509 = null;

			Collection<X509CertificateHolder> matches = certStore == null
					? List.of()
					: certStore.getMatches(signer.getSID());
			X509CertificateHolder holder = matches.isEmpty() ? null : matches.iterator().next();
			if (holder == null) {
				erros.add("Certificado do signatário não encontrado na assinatura.");
			} else {
				try {
					x509 = new JcaX509CertificateConverter().getCertificate(holder);
				} catch (Exception e) {
					erros.add("Não foi possível converter o certificado do signatário.");
				}
			}

			if (x509 != null) {
				try {
					assinaturaValida = signer.verify(new JcaSimpleSignerInfoVerifierBuilder().build(x509));
					if (!assinaturaValida) {
						erros.add("Assinatura criptográfica inválida.");
					}
				} catch (Exception e) {
					erros.add("Falha ao verificar a assinatura criptográfica.");
				}
				try {
					conteudoCorresponde = verificarConteudo(signer, conteudo, assinaturaValida);
					if (!conteudoCorresponde) {
						erros.add("O conteúdo não corresponde ao hash assinado.");
					}
				} catch (Exception e) {
					erros.add("Falha ao conferir o hash do conteúdo assinado.");
				}
			}

			Instant assinadoEm = extrairAssinadoEm(signer);
			Instant dataAssinatura = assinadoEm != null ? assinadoEm : agora;
			boolean certificadoValidoNaAssinatura = x509 != null && validoEm(x509, dataAssinatura);
			boolean certificadoValidoAgora = x509 != null && validoEm(x509, agora);
			if (x509 != null && !certificadoValidoNaAssinatura) {
				erros.add("Certificado não estava válido na data da assinatura.");
			}

			Boolean cadeiaConfiavel = validarCadeiaSeConfigurada(x509, certStore, erros);
			CertificadoInfo certificadoInfo = x509 == null
					? null
					: CertificadoInfoMapper.paraInfo(new Certificado(x509), null, null, certificadoValidoAgora);

			AssinaturaValidada validada = new AssinaturaValidada(
					"CMS_PKCS7",
					AlgoritmoNomes.descrever(signer.getDigestAlgOID(), signer.getEncryptionAlgOID()),
					assinaturaValida,
					conteudoCorresponde,
					Hashes.iso(assinadoEm),
					certificadoValidoNaAssinatura,
					certificadoValidoAgora,
					cadeiaConfiavel,
					certificadoInfo,
					List.copyOf(erros));
			assinaturas.add(validada);

			boolean valida = assinaturaValida
					&& conteudoCorresponde
					&& x509 != null
					&& certificadoValidoNaAssinatura
					&& (cadeiaConfiavel == null || cadeiaConfiavel);
			if (!valida) {
				todasValidas = false;
			}
			for (String erro : erros) {
				errosGerais.add(signers.size() > 1 ? "Signatário " + indice + ": " + erro : erro);
			}
		}

		return new ResultadoValidacao(todasValidas, tipoFinal.name(), arquivoInfo,
				List.copyOf(assinaturas), List.copyOf(errosGerais));
	}

	private static boolean verificarConteudo(SignerInformation signer, byte[] conteudo, boolean assinaturaValida)
			throws Exception {
		byte[] esperado = extrairMessageDigestAssinado(signer);
		if (esperado == null) {
			return assinaturaValida;
		}
		DigestCalculatorProvider provider = new JcaDigestCalculatorProviderBuilder().build();
		DigestCalculator calculator = provider.get(signer.getDigestAlgorithmID());
		try (OutputStream out = calculator.getOutputStream()) {
			out.write(conteudo);
		}
		byte[] calculado = calculator.getDigest();
		return MessageDigest.isEqual(esperado, calculado);
	}

	private static byte[] extrairMessageDigestAssinado(SignerInformation signer) {
		AttributeTable attributes = signer.getSignedAttributes();
		if (attributes == null) {
			return null;
		}
		Attribute attribute = attributes.get(PKCSObjectIdentifiers.pkcs_9_at_messageDigest);
		if (attribute == null) {
			return null;
		}
		ASN1Set values = attribute.getAttrValues();
		if (values == null || values.size() == 0) {
			return null;
		}
		ASN1Encodable value = values.getObjectAt(0);
		if (value instanceof org.bouncycastle.asn1.ASN1OctetString octet) {
			return octet.getOctets();
		}
		return org.bouncycastle.asn1.ASN1OctetString.getInstance(value).getOctets();
	}

	private static Instant extrairAssinadoEm(SignerInformation signer) {
		AttributeTable attributes = signer.getSignedAttributes();
		if (attributes == null) {
			return null;
		}
		Attribute attribute = attributes.get(PKCSObjectIdentifiers.pkcs_9_at_signingTime);
		if (attribute == null) {
			return null;
		}
		ASN1Set values = attribute.getAttrValues();
		if (values == null || values.size() == 0) {
			return null;
		}
		try {
			ASN1Encodable value = values.getObjectAt(0);
			Date date;
			if (value instanceof ASN1UTCTime utc) {
				date = utc.getAdjustedDate();
			} else if (value instanceof ASN1GeneralizedTime generalized) {
				date = generalized.getDate();
			} else {
				date = Time.getInstance(value).getDate();
			}
			return date == null ? null : date.toInstant();
		} catch (Exception e) {
			log.debug("Data de assinatura não pôde ser extraída: {}", e.getMessage());
			return null;
		}
	}

	private static boolean validoEm(X509Certificate certificate, Instant instante) {
		return !instante.isBefore(certificate.getNotBefore().toInstant())
				&& !instante.isAfter(certificate.getNotAfter().toInstant());
	}

	private Boolean validarCadeiaSeConfigurada(X509Certificate x509, Store<X509CertificateHolder> certStore,
			List<String> erros) {
		String truststore = settings.truststore();
		if (truststore.isBlank() || x509 == null) {
			return null;
		}
		try {
			boolean confiavel = validarCadeia(x509, certStore, Path.of(truststore));
			if (!confiavel) {
				erros.add("Cadeia de certificados não confiável para a truststore configurada.");
			}
			return confiavel;
		} catch (CertificadoException e) {
			erros.add(e.getMessage());
			return false;
		} catch (RuntimeException e) {
			erros.add("Não foi possível validar a cadeia de certificados.");
			return false;
		}
	}

	private boolean validarCadeia(X509Certificate leaf, Store<X509CertificateHolder> certStore, Path truststorePath) {
		KeyStore trustStore = carregarTruststore(truststorePath);
		List<X509Certificate> cadeia = ordenarCadeia(leaf, certStore);
		try {
			CertificateFactory factory = CertificateFactory.getInstance("X.509");
			CertPath certPath = factory.generateCertPath(cadeia);
			PKIXParameters parameters = new PKIXParameters(trustStore);
			parameters.setRevocationEnabled(false);
			CertPathValidator validator = CertPathValidator.getInstance("PKIX");
			validator.validate(certPath, parameters);
			return true;
		} catch (CertPathValidatorException e) {
			log.debug("Cadeia não confiável: {}", e.getMessage());
			return false;
		} catch (InvalidAlgorithmParameterException | java.security.cert.CertificateException e) {
			throw new CertificadoException("Não foi possível validar a cadeia de certificados.", e);
		} catch (java.security.GeneralSecurityException e) {
			throw new CertificadoException("Não foi possível validar a cadeia de certificados.", e);
		}
	}

	private static List<X509Certificate> ordenarCadeia(X509Certificate leaf,
			Store<X509CertificateHolder> certStore) {
		List<X509Certificate> todos = new ArrayList<>();
		todos.add(leaf);
		if (certStore != null) {
			Collection<X509CertificateHolder> holders = certStore.getMatches(new Selector<X509CertificateHolder>() {
				@Override
				public boolean match(X509CertificateHolder holder) {
					return true;
				}

				@Override
				public Object clone() {
					return this;
				}
			});
			JcaX509CertificateConverter converter = new JcaX509CertificateConverter();
			for (X509CertificateHolder holder : holders) {
				try {
					X509Certificate cert = converter.getCertificate(holder);
					if (!todos.contains(cert)) {
						todos.add(cert);
					}
				} catch (Exception ignored) {
					// certificado inválido no store é ignorado
				}
			}
		}
		List<X509Certificate> ordenados = new ArrayList<>();
		Set<X509Certificate> usados = new LinkedHashSet<>();
		X509Certificate atual = leaf;
		usados.add(atual);
		ordenados.add(atual);
		for (int i = 0; i < todos.size(); i++) {
			X509Certificate proximo = null;
			for (X509Certificate candidato : todos) {
				if (!usados.contains(candidato)
						&& atual.getIssuerX500Principal().equals(candidato.getSubjectX500Principal())) {
					proximo = candidato;
					break;
				}
			}
			if (proximo == null) {
				break;
			}
			usados.add(proximo);
			ordenados.add(proximo);
			atual = proximo;
		}
		return ordenados;
	}

	private static KeyStore carregarTruststore(Path truststorePath) {
		if (truststorePath == null || !Files.isRegularFile(truststorePath)) {
			throw new CertificadoException("Truststore configurada não encontrada: " + truststorePath);
		}
		String detectado;
		try {
			detectado = A1KeyStore.detectarTipo(truststorePath);
		} catch (CertificadoException e) {
			throw new CertificadoException("Não foi possível ler a truststore configurada.");
		}
		List<String> tipos = new ArrayList<>();
		tipos.add(detectado);
		tipos.add(A1KeyStore.TIPO_PKCS12.equals(detectado) ? A1KeyStore.TIPO_JKS : A1KeyStore.TIPO_PKCS12);
		for (String tipo : tipos) {
			try (InputStream in = Files.newInputStream(truststorePath)) {
				KeyStore ks = KeyStore.getInstance(tipo);
				ks.load(in, new char[0]);
				return ks;
			} catch (Exception ignored) {
				// tenta o próximo formato
			}
		}
		throw new CertificadoException("Não foi possível carregar a truststore configurada. Verifique o arquivo e a senha vazia.");
	}
}
