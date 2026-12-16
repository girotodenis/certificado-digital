package com.dsg.nexusmod.certificado.assinatura;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Collection;

import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.SignerInformation;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.bouncycastle.util.Selector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.certificado.api.AssinaturaGerada;
import com.dsg.nexusmod.certificado.api.OpcoesAssinatura;
import com.dsg.nexusmod.certificado.api.ResultadoAssinatura;
import com.dsg.nexusmod.certificado.api.TipoAssinatura;
import com.dsg.nexusmod.certificado.certificado.A1KeyStore;
import com.dsg.nexusmod.certificado.certificado.Certificado;
import com.dsg.nexusmod.certificado.certificado.CertificadoException;
import com.dsg.nexusmod.certificado.certificado.CertificadoService;
import com.dsg.nexusmod.certificado.json.JsonWriter;
import com.dsg.nexusmod.certificado.settings.CertificadoSettings;
import com.dsg.nexusmod.certificado.support.CertificadoTestFactory;
import com.dsg.nexusmod.certificado.support.CertificadoTestFactory.CadeiaGerada;
import com.dsg.nexusmod.certificado.support.CertificadoTestFactory.CertificadoGerado;

class AssinaturaServiceTest {

	@TempDir
	Path tempDir;

	private final AssinaturaService service = new AssinaturaService(new CertificadoSettings(null));

	@Test
	void deveGerarAssinaturasAnexadaEDestacada() throws Exception {
		CertificadoGerado gerado = CertificadoTestFactory.gerarCertificadoValido("TITULAR TESTE", "12345678901");
		Path arquivo = CertificadoTestFactory.gravarKeystore(tempDir.resolve("a1.p12"), "PKCS12", gerado,
				CertificadoTestFactory.SENHA);
		byte[] conteudo = "conteúdo do contrato".getBytes(StandardCharsets.UTF_8);

		try (A1KeyStore keyStore = new A1KeyStore(arquivo, "PKCS12")) {
			keyStore.load(CertificadoTestFactory.SENHA);
			Certificado certificado = new CertificadoService().certificados(keyStore).get(0);
			OpcoesAssinatura opcoes = OpcoesAssinatura.builder("a1:3").build();
			ResultadoOperacaoAssinatura operacao = service.assinar(conteudo, "contrato.pdf",
					Instant.parse("2026-12-16T20:00:00Z"), certificado, "a1:3", "A1", opcoes);

			ResultadoAssinatura resultado = operacao.resultado();
			assertTrue(resultado.ok());
			assertEquals(2, resultado.assinaturas().size());
			assertEquals("contrato.pdf", resultado.arquivo().nome());
			assertEquals(conteudo.length, resultado.arquivo().tamanhoBytes());
			assertEquals(64, resultado.arquivo().sha256().length());
			assertEquals(128, resultado.arquivo().sha512().length());
			assertEquals("2026-12-16T20:00:00Z", resultado.arquivo().modificadoEm());
			assertEquals("a1:3", resultado.certificado().id());
			assertEquals("A1", resultado.certificado().tipo());
			assertEquals("TITULAR TESTE", resultado.certificado().titular());
			assertEquals("12345678901", resultado.certificado().pessoa().cpf());
			assertEquals("PF", resultado.certificado().pessoa().tipo());

			AssinaturaGerada anexada = resultado.assinaturas().stream()
					.filter(a -> "ATTACHED".equals(a.tipo())).findFirst().orElseThrow();
			AssinaturaGerada destacada = resultado.assinaturas().stream()
					.filter(a -> "DETACHED".equals(a.tipo())).findFirst().orElseThrow();
			assertEquals("CMS_PKCS7", anexada.formato());
			assertEquals("SHA256withRSA", anexada.algoritmo());
			assertEquals("contrato.pdf.p7m", anexada.arquivo());
			assertEquals("contrato.pdf.p7s", destacada.arquivo());
			assertNotNull(anexada.base64());
			assertNotNull(destacada.base64());
			assertEquals(64, anexada.sha256().length());
			assertTrue(anexada.incluiCadeia());

			byte[] cmsAnexado = operacao.bytes(TipoAssinatura.ATTACHED).orElseThrow();
			CMSSignedData dadosAnexado = new CMSSignedData(cmsAnexado);
			assertFalse(dadosAnexado.isDetachedSignature());
			if (dadosAnexado.getSignedContent().getContent() instanceof byte[] conteudoEmbutido) {
				assertArrayEquals(conteudo, conteudoEmbutido);
			}
			verificarAssinatura(dadosAnexado);

			byte[] cmsDestacado = operacao.bytes(TipoAssinatura.DETACHED).orElseThrow();
			CMSSignedData dadosDestacado = new CMSSignedData(new CMSProcessableByteArray(conteudo), cmsDestacado);
			assertTrue(dadosDestacado.isDetachedSignature());
			verificarAssinatura(dadosDestacado);

			String json = JsonWriter.toJson(resultado);
			assertTrue(json.contains("\"ok\": true"));
			assertTrue(json.contains("\"sha512\""));
			assertTrue(json.contains("\"base64\""));
		}
	}

	@Test
	void algoritmoConfiguravelEDefaultsDasConfiguracoes() throws Exception {
		CertificadoGerado gerado = CertificadoTestFactory.gerarCertificadoValido("ALGORITMO", null);
		Path arquivo = CertificadoTestFactory.gravarKeystore(tempDir.resolve("alg.p12"), "PKCS12", gerado,
				CertificadoTestFactory.SENHA);
		byte[] conteudo = "abc".getBytes(StandardCharsets.UTF_8);
		try (A1KeyStore keyStore = new A1KeyStore(arquivo, "PKCS12")) {
			keyStore.load(CertificadoTestFactory.SENHA);
			Certificado certificado = new CertificadoService().certificados(keyStore).get(0);
			OpcoesAssinatura opcoes = OpcoesAssinatura.builder("a1:1")
					.algoritmo("SHA384withRSA")
					.gerarAnexada(true)
					.gerarDestacada(false)
					.build();
			ResultadoAssinatura resultado = service.assinar(conteudo, "doc.txt", null, certificado,
					"a1:1", "A1", opcoes).resultado();
			assertEquals(1, resultado.assinaturas().size());
			assertEquals("SHA384withRSA", resultado.assinaturas().get(0).algoritmo());
			assertFalse("DETACHED".equals(resultado.assinaturas().get(0).tipo()));
		}
	}

	@Test
	void deveIncluirOuOmitirCadeia() throws Exception {
		CadeiaGerada cadeia = CertificadoTestFactory.gerarCadeia("TITULAR CADEIA", "12345678901");
		Path arquivo = CertificadoTestFactory.gravarKeystoreCadeia(tempDir.resolve("cadeia.p12"), "PKCS12",
				cadeia, CertificadoTestFactory.SENHA);
		byte[] conteudo = "conteudo".getBytes(StandardCharsets.UTF_8);
		try (A1KeyStore keyStore = new A1KeyStore(arquivo, "PKCS12")) {
			keyStore.load(CertificadoTestFactory.SENHA);
			Certificado certificado = new CertificadoService().certificados(keyStore).get(0);

			ResultadoOperacaoAssinatura comCadeia = service.assinar(conteudo, "doc.txt", null, certificado,
					"a1:1", "A1", OpcoesAssinatura.builder("a1:1").gerarDestacada(false)
							.incluirCadeia(true).build());
			ResultadoOperacaoAssinatura semCadeia = service.assinar(conteudo, "doc.txt", null, certificado,
					"a1:1", "A1", OpcoesAssinatura.builder("a1:1").gerarDestacada(false)
							.incluirCadeia(false).build());

			assertEquals(2, contarCertificados(comCadeia.bytes(TipoAssinatura.ATTACHED).orElseThrow()));
			assertEquals(1, contarCertificados(semCadeia.bytes(TipoAssinatura.ATTACHED).orElseThrow()));
			assertTrue(comCadeia.resultado().assinaturas().get(0).incluiCadeia());
			assertFalse(semCadeia.resultado().assinaturas().get(0).incluiCadeia());
		}
	}

	@Test
	void deveBloquearCertificadoVencidoQuandoConfigurado() throws Exception {
		CertificadoGerado gerado = CertificadoTestFactory.gerarCertificadoVencido("VENCIDO", null);
		Path arquivo = CertificadoTestFactory.gravarKeystore(tempDir.resolve("vencido.p12"), "PKCS12", gerado,
				CertificadoTestFactory.SENHA);
		byte[] conteudo = "abc".getBytes(StandardCharsets.UTF_8);
		try (A1KeyStore keyStore = new A1KeyStore(arquivo, "PKCS12")) {
			keyStore.load(CertificadoTestFactory.SENHA);
			Certificado certificado = new CertificadoService().certificados(keyStore).get(0);
			CertificadoException erro = assertThrows(CertificadoException.class,
					() -> service.assinar(conteudo, "doc.txt", null, certificado, "a1:1", "A1",
							OpcoesAssinatura.builder("a1:1").build()));
			assertTrue(erro.getMessage().toLowerCase().contains("validade"));

			ResultadoAssinatura permitido = service.assinar(conteudo, "doc.txt", null, certificado, "a1:1", "A1",
					OpcoesAssinatura.builder("a1:1").gerarAnexada(true).gerarDestacada(false)
							.bloquearCertificadoVencido(false).build()).resultado();
			assertTrue(permitido.ok());
			assertFalse(permitido.certificado().valido());
		}
	}

	@Test
	void deveExigirAoMenosUmFormato() throws Exception {
		CertificadoGerado gerado = CertificadoTestFactory.gerarCertificadoValido("FORMATO", null);
		Path arquivo = CertificadoTestFactory.gravarKeystore(tempDir.resolve("formato.p12"), "PKCS12", gerado,
				CertificadoTestFactory.SENHA);
		try (A1KeyStore keyStore = new A1KeyStore(arquivo, "PKCS12")) {
			keyStore.load(CertificadoTestFactory.SENHA);
			Certificado certificado = new CertificadoService().certificados(keyStore).get(0);
			assertThrows(CertificadoException.class,
					() -> service.assinar("abc".getBytes(StandardCharsets.UTF_8), "doc.txt", null,
							certificado, "a1:1", "A1",
							OpcoesAssinatura.builder("a1:1").gerarAnexada(false).gerarDestacada(false).build()));
		}
	}

	private static void verificarAssinatura(CMSSignedData dados) throws Exception {
		Collection<SignerInformation> signers = dados.getSignerInfos().getSigners();
		assertEquals(1, signers.size());
		SignerInformation signer = signers.iterator().next();
		@SuppressWarnings("unchecked")
		Collection<X509CertificateHolder> matches = dados.getCertificates().getMatches(signer.getSID());
		X509CertificateHolder holder = matches.iterator().next();
		assertTrue(signer.verify(new JcaSimpleSignerInfoVerifierBuilder()
				.build(new JcaX509CertificateConverter().getCertificate(holder))));
	}

	private static int contarCertificados(byte[] cms) throws Exception {
		CMSSignedData dados = new CMSSignedData(cms);
		return dados.getCertificates().getMatches(new Selector<X509CertificateHolder>() {
			@Override
			public boolean match(X509CertificateHolder holder) {
				return true;
			}

			@Override
			public Object clone() {
				return this;
			}
		}).size();
	}
}
