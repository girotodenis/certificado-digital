package com.dsg.nexusmod.certificado.assinatura;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.certificado.api.AssinaturaValidada;
import com.dsg.nexusmod.certificado.api.OpcoesAssinatura;
import com.dsg.nexusmod.certificado.api.ResultadoAssinatura;
import com.dsg.nexusmod.certificado.api.ResultadoValidacao;
import com.dsg.nexusmod.certificado.api.TipoAssinatura;
import com.dsg.nexusmod.certificado.certificado.A1KeyStore;
import com.dsg.nexusmod.certificado.certificado.Certificado;
import com.dsg.nexusmod.certificado.certificado.CertificadoService;
import com.dsg.nexusmod.certificado.settings.CertificadoSettings;
import com.dsg.nexusmod.certificado.support.CertificadoTestFactory;
import com.dsg.nexusmod.certificado.support.CertificadoTestFactory.CadeiaGerada;
import com.dsg.nexusmod.certificado.support.CertificadoTestFactory.CertificadoGerado;
import com.dsg.nexusmod.certificado.support.InMemorySettingsService;

class ValidacaoServiceTest {

	@TempDir
	Path tempDir;

	private final AssinaturaService assinaturaService = new AssinaturaService(new CertificadoSettings(null));
	private final ValidacaoService validacaoService = new ValidacaoService(new CertificadoSettings(null));

	private record Assinaturas(byte[] anexada, byte[] destacada, byte[] conteudo) {
	}

	private Assinaturas assinarValido(String cpf) throws Exception {
		CertificadoGerado gerado = CertificadoTestFactory.gerarCertificadoValido("TITULAR TESTE", cpf);
		Path arquivo = CertificadoTestFactory.gravarKeystore(tempDir.resolve("valido-" + System.nanoTime() + ".p12"),
				"PKCS12", gerado, CertificadoTestFactory.SENHA);
		byte[] conteudo = "conteúdo original".getBytes(StandardCharsets.UTF_8);
		try (A1KeyStore keyStore = new A1KeyStore(arquivo, "PKCS12")) {
			keyStore.load(CertificadoTestFactory.SENHA);
			Certificado certificado = new CertificadoService().certificados(keyStore).get(0);
			ResultadoOperacaoAssinatura operacao = assinaturaService.assinar(conteudo, "contrato.pdf",
					Instant.now(), certificado, "a1:1", "A1", OpcoesAssinatura.builder("a1:1").build());
			return new Assinaturas(
					operacao.bytes(TipoAssinatura.ATTACHED).orElseThrow(),
					operacao.bytes(TipoAssinatura.DETACHED).orElseThrow(),
					conteudo);
		}
	}

	@Test
	void deveValidarAssinaturaAnexada() throws Exception {
		Assinaturas assinaturas = assinarValido("12345678901");
		ResultadoValidacao resultado = validacaoService.validar(null, assinaturas.anexada(),
				TipoAssinatura.ATTACHED, "contrato.pdf.p7m");

		assertTrue(resultado.valido());
		assertEquals("ATTACHED", resultado.tipo());
		assertNotNull(resultado.arquivo());
		assertEquals(assinaturas.conteudo().length, resultado.arquivo().tamanhoBytes());
		assertEquals(1, resultado.assinaturas().size());
		AssinaturaValidada validada = resultado.assinaturas().get(0);
		assertEquals("CMS_PKCS7", validada.formato());
		assertTrue(validada.assinaturaValida());
		assertTrue(validada.conteudoCorresponde());
		assertTrue(validada.certificadoValidoNaAssinatura());
		assertTrue(validada.certificadoValidoAgora());
		assertNull(validada.cadeiaConfiavel());
		assertNotNull(validada.assinadoEm());
		assertEquals("TITULAR TESTE", validada.certificado().titular());
		assertEquals("12345678901", validada.certificado().pessoa().cpf());
		assertTrue(validada.erros().isEmpty());
		assertTrue(resultado.erros().isEmpty());
	}

	@Test
	void deveValidarAssinaturaDestacada() throws Exception {
		Assinaturas assinaturas = assinarValido("12345678901");
		ResultadoValidacao resultado = validacaoService.validar(assinaturas.conteudo(), assinaturas.destacada(),
				TipoAssinatura.DETACHED, "contrato.pdf");

		assertTrue(resultado.valido());
		assertEquals("DETACHED", resultado.tipo());
		assertTrue(resultado.assinaturas().get(0).assinaturaValida());
		assertTrue(resultado.assinaturas().get(0).conteudoCorresponde());
		assertEquals(64, resultado.arquivo().sha256().length());
	}

	@Test
	void deveDetectarConteudoAdulteradoEmAssinaturaDestacada() throws Exception {
		Assinaturas assinaturas = assinarValido("12345678901");
		byte[] adulterado = assinaturas.conteudo().clone();
		adulterado[0] ^= 0x01;
		ResultadoValidacao resultado = validacaoService.validar(adulterado, assinaturas.destacada(),
				TipoAssinatura.DETACHED, "contrato.pdf");

		assertFalse(resultado.valido());
		AssinaturaValidada validada = resultado.assinaturas().get(0);
		assertFalse(validada.conteudoCorresponde());
		assertFalse(resultado.erros().isEmpty());
	}

	@Test
	void deveDetectarAssinaturaCorrompida() throws Exception {
		Assinaturas assinaturas = assinarValido("12345678901");
		byte[] corrompida = assinaturas.destacada().clone();
		corrompida[corrompida.length - 1] ^= 0x7F;
		ResultadoValidacao resultado = validacaoService.validar(assinaturas.conteudo(), corrompida,
				TipoAssinatura.DETACHED, "contrato.pdf");

		assertFalse(resultado.valido());
		assertFalse(resultado.erros().isEmpty());
	}

	@Test
	void assinaturaDestacadaExigeArquivoOriginal() throws Exception {
		Assinaturas assinaturas = assinarValido("12345678901");
		ResultadoValidacao resultado = validacaoService.validar(null, assinaturas.destacada(),
				TipoAssinatura.DETACHED);

		assertFalse(resultado.valido());
		assertTrue(resultado.erros().stream().anyMatch(e -> e.contains("original")));
	}

	@Test
	void assinaturaCmsInvalidaDeveRetornarErroAmigavel() {
		ResultadoValidacao resultado = validacaoService.validar(null, new byte[] { 1, 2, 3, 4 },
				TipoAssinatura.ATTACHED);
		assertFalse(resultado.valido());
		assertFalse(resultado.erros().isEmpty());
	}

	@Test
	void certificadoVencidoDeveSerSinalizado() throws Exception {
		CertificadoGerado gerado = CertificadoTestFactory.gerarCertificadoVencido("VENCIDO", null);
		Path arquivo = CertificadoTestFactory.gravarKeystore(tempDir.resolve("vencido.p12"), "PKCS12", gerado,
				CertificadoTestFactory.SENHA);
		byte[] conteudo = "abc".getBytes(StandardCharsets.UTF_8);
		try (A1KeyStore keyStore = new A1KeyStore(arquivo, "PKCS12")) {
			keyStore.load(CertificadoTestFactory.SENHA);
			Certificado certificado = new CertificadoService().certificados(keyStore).get(0);
			ResultadoOperacaoAssinatura operacao = assinaturaService.assinar(conteudo, "doc.txt", null,
					certificado, "a1:1", "A1", OpcoesAssinatura.builder("a1:1").gerarDestacada(false)
							.bloquearCertificadoVencido(false).build());
			ResultadoValidacao resultado = validacaoService.validar(null,
					operacao.bytes(TipoAssinatura.ATTACHED).orElseThrow(), TipoAssinatura.ATTACHED);
			assertFalse(resultado.valido());
			AssinaturaValidada validada = resultado.assinaturas().get(0);
			assertFalse(validada.certificadoValidoNaAssinatura());
			assertFalse(validada.certificadoValidoAgora());
			assertTrue(validada.erros().stream().anyMatch(e -> e.contains("data da assinatura")));
		}
	}

	@Test
	void deveValidarCadeiaOpcionalComTruststore() throws Exception {
		CadeiaGerada cadeia = CertificadoTestFactory.gerarCadeia("TITULAR CADEIA", "12345678901");
		Path arquivo = CertificadoTestFactory.gravarKeystoreCadeia(tempDir.resolve("cadeia-val.p12"), "PKCS12",
				cadeia, CertificadoTestFactory.SENHA);
		byte[] conteudo = "conteudo".getBytes(StandardCharsets.UTF_8);
		byte[] cms;
		try (A1KeyStore keyStore = new A1KeyStore(arquivo, "PKCS12")) {
			keyStore.load(CertificadoTestFactory.SENHA);
			Certificado certificado = new CertificadoService().certificados(keyStore).get(0);
			ResultadoAssinatura resultado = assinaturaService.assinar(conteudo, "doc.txt", null, certificado,
					"a1:1", "A1", OpcoesAssinatura.builder("a1:1").gerarDestacada(false).incluirCadeia(true)
							.build()).resultado();
			assertTrue(resultado.ok());
			cms = Base64.getDecoder().decode(resultado.assinaturas().get(0).base64());
		}

		Path truststore = CertificadoTestFactory.gravarTruststore(tempDir.resolve("trust.jks"), "JKS",
				cadeia.ca(), new char[0]);
		InMemorySettingsService settings = new InMemorySettingsService();
		settings.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_TRUSTSTORE, truststore.toString());
		ValidacaoService comTrust = new ValidacaoService(new CertificadoSettings(settings));
		ResultadoValidacao confiavel = comTrust.validar(null, cms, TipoAssinatura.ATTACHED);
		assertTrue(confiavel.valido());
		assertEquals(Boolean.TRUE, confiavel.assinaturas().get(0).cadeiaConfiavel());
		assertTrue(confiavel.erros().isEmpty());

		CertificadoGerado outro = CertificadoTestFactory.gerarCertificadoValido("OUTRA AC", null);
		Path truststoreRuim = CertificadoTestFactory.gravarTruststore(tempDir.resolve("trust-ruim.jks"), "JKS",
				outro.certificate(), new char[0]);
		settings.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_TRUSTSTORE, truststoreRuim.toString());
		ResultadoValidacao naoConfiavel = comTrust.validar(null, cms, TipoAssinatura.ATTACHED);
		assertFalse(naoConfiavel.valido());
		assertEquals(Boolean.FALSE, naoConfiavel.assinaturas().get(0).cadeiaConfiavel());
		assertTrue(naoConfiavel.erros().stream().anyMatch(e -> e.contains("não confiável")));
	}
}
