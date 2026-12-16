package com.dsg.nexusmod.certificado.assinatura;

import java.io.IOException;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cert.jcajce.JcaX509CertificateHolder;
import org.bouncycastle.cms.CMSException;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.CMSSignedDataGenerator;
import org.bouncycastle.cms.CMSTypedData;
import org.bouncycastle.cms.SignerInfoGenerator;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.DigestCalculatorProvider;
import org.bouncycastle.operator.OperatorCreationException;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;

import com.dsg.nexusmod.certificado.api.ArquivoInfo;
import com.dsg.nexusmod.certificado.api.AssinaturaGerada;
import com.dsg.nexusmod.certificado.api.OpcoesAssinatura;
import com.dsg.nexusmod.certificado.api.ResultadoAssinatura;
import com.dsg.nexusmod.certificado.api.TipoAssinatura;
import com.dsg.nexusmod.certificado.certificado.Certificado;
import com.dsg.nexusmod.certificado.certificado.CertificadoException;
import com.dsg.nexusmod.certificado.certificado.CertificadoInfoMapper;
import com.dsg.nexusmod.certificado.settings.CertificadoSettings;
import com.dsg.nexusmod.certificado.util.Hashes;

/**
 * Geração de assinaturas CMS/PKCS#7 anexadas (.p7m) e destacadas (.p7s).
 */
public class AssinaturaService {

	private final CertificadoSettings settings;

	public AssinaturaService(CertificadoSettings settings) {
		this.settings = settings == null ? new CertificadoSettings(null) : settings;
	}

	public ResultadoOperacaoAssinatura assinar(byte[] conteudo, String nomeArquivo, Instant modificadoEm,
			Certificado certificado, String certificadoId, String tipoCertificado, OpcoesAssinatura opcoes) {
		if (conteudo == null) {
			throw new CertificadoException("Conteúdo a assinar não informado.");
		}
		if (certificado == null) {
			throw new CertificadoException("Certificado para assinatura não informado.");
		}
		boolean gerarAnexada = opcoes != null && opcoes.gerarAnexada() != null
				? opcoes.gerarAnexada()
				: settings.gerarAnexada();
		boolean gerarDestacada = opcoes != null && opcoes.gerarDestacada() != null
				? opcoes.gerarDestacada()
				: settings.gerarDestacada();
		if (!gerarAnexada && !gerarDestacada) {
			throw new CertificadoException("Selecione ao menos um formato de assinatura (anexada ou destacada).");
		}
		String algoritmo = opcoes != null && opcoes.algoritmo() != null && !opcoes.algoritmo().isBlank()
				? opcoes.algoritmo().trim()
				: settings.algoritmo();
		boolean incluirCadeia = opcoes != null && opcoes.incluirCadeia() != null
				? opcoes.incluirCadeia()
				: settings.incluirCadeia();
		boolean bloquearVencido = opcoes != null && opcoes.bloquearCertificadoVencido() != null
				? opcoes.bloquearCertificadoVencido()
				: settings.bloquearCertificadoVencido();
		if (bloquearVencido && !certificado.isValido()) {
			throw new CertificadoException(
					"Certificado fora do prazo de validade. A assinatura foi bloqueada pelas configurações.");
		}
		PrivateKey privateKey = certificado.getPrivateKey();
		if (privateKey == null) {
			throw new CertificadoException("O certificado selecionado não possui chave privada disponível.");
		}

		String nomeBase = nomeArquivo == null || nomeArquivo.isBlank() ? "conteudo.bin" : nomeArquivo;
		ArquivoInfo arquivoInfo = Hashes.arquivoInfo(conteudo, nomeBase, modificadoEm);
		boolean incluirBase64 = settings.jsonIncluirAssinaturaBase64();
		List<AssinaturaGerada> assinaturas = new ArrayList<>();
		List<AssinaturaGeradaBytes> bytesGerados = new ArrayList<>();
		try {
			if (gerarAnexada) {
				byte[] cms = gerarCms(conteudo, certificado, privateKey, algoritmo, true, incluirCadeia);
				assinaturas.add(criarAssinatura(cms, TipoAssinatura.ATTACHED, algoritmo,
						nomeBase + ".p7m", incluirCadeia, incluirBase64));
				bytesGerados.add(new AssinaturaGeradaBytes(TipoAssinatura.ATTACHED, cms));
			}
			if (gerarDestacada) {
				byte[] cms = gerarCms(conteudo, certificado, privateKey, algoritmo, false, incluirCadeia);
				assinaturas.add(criarAssinatura(cms, TipoAssinatura.DETACHED, algoritmo,
						nomeBase + ".p7s", incluirCadeia, incluirBase64));
				bytesGerados.add(new AssinaturaGeradaBytes(TipoAssinatura.DETACHED, cms));
			}
		} catch (CertificadoException e) {
			throw e;
		} catch (Exception e) {
			throw new CertificadoException("Não foi possível gerar a assinatura digital.", e);
		}

		String geradoEm = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();
		ResultadoAssinatura resultado = new ResultadoAssinatura(
				true,
				geradoEm,
				arquivoInfo,
				CertificadoInfoMapper.paraInfo(certificado, certificadoId, tipoCertificado),
				assinaturas,
				List.of());
		return new ResultadoOperacaoAssinatura(resultado, bytesGerados);
	}

	private static AssinaturaGerada criarAssinatura(byte[] cms, TipoAssinatura tipo, String algoritmo,
			String arquivo, boolean incluirCadeia, boolean incluirBase64) {
		return new AssinaturaGerada(
				"CMS_PKCS7",
				tipo.name(),
				algoritmo,
				arquivo,
				cms.length,
				Hashes.sha256Hex(cms),
				incluirCadeia,
				incluirBase64 ? Base64.getEncoder().encodeToString(cms) : null,
				null);
	}

	private static byte[] gerarCms(byte[] conteudo, Certificado certificado, PrivateKey privateKey,
			String algoritmo, boolean attached, boolean incluirCadeia)
			throws OperatorCreationException, CMSException, IOException, java.security.cert.CertificateEncodingException {
		CMSSignedDataGenerator generator = new CMSSignedDataGenerator();
		X509Certificate leaf = certificado.getCertificate();
		X509CertificateHolder leafHolder = new JcaX509CertificateHolder(leaf);
		ContentSigner signer = new JcaContentSignerBuilder(algoritmo).build(privateKey);
		DigestCalculatorProvider digestProvider = new JcaDigestCalculatorProviderBuilder().build();
		SignerInfoGenerator signerInfo = new JcaSignerInfoGeneratorBuilder(digestProvider)
				.build(signer, leafHolder);
		generator.addSignerInfoGenerator(signerInfo);

		List<X509CertificateHolder> cadeia = new ArrayList<>();
		if (incluirCadeia) {
			for (Certificate cert : certificado.getCertificateChain()) {
				if (cert instanceof X509Certificate x509) {
					X509CertificateHolder holder = new JcaX509CertificateHolder(x509);
					if (!cadeia.contains(holder)) {
						cadeia.add(holder);
					}
				}
			}
		}
		if (!cadeia.contains(leafHolder)) {
			cadeia.add(0, leafHolder);
		}
		generator.addCertificates(new JcaCertStore(cadeia));

		CMSTypedData msg = new CMSProcessableByteArray(conteudo);
		CMSSignedData signedData = generator.generate(msg, attached);
		return signedData.getEncoded();
	}
}
