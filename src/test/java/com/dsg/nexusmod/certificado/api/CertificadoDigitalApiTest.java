package com.dsg.nexusmod.certificado.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.certificado.CertificadoContext;
import com.dsg.nexusmod.certificado.driver.A1Registro;
import com.dsg.nexusmod.certificado.support.CertificadoTestFactory;
import com.dsg.nexusmod.certificado.support.CertificadoTestFactory.CertificadoGerado;
import com.dsg.nexusmod.certificado.support.TestPluginServices;

class CertificadoDigitalApiTest {

	@TempDir
	Path tempDir;

	@Test
	void deveAssinarEValidarPelaApiPublica() throws Exception {
		CertificadoGerado gerado = CertificadoTestFactory.gerarCertificadoValido("API TITULAR", "12345678901");
		Path arquivo = CertificadoTestFactory.gravarKeystore(tempDir.resolve("api.p12"), "PKCS12", gerado,
				CertificadoTestFactory.SENHA);
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoContext context = CertificadoContext.criar(services);
			try {
				A1Registro registro = context.a1Service().importar(arquivo, "Certificado API");
				String id = "a1:" + registro.id();
				CertificadoDigitalApi api = context.api();

				List<CertificadoRegistrado> registros = api.listarCertificadosRegistrados();
				assertTrue(registros.stream().anyMatch(r -> id.equals(r.id()) && "A1".equals(r.tipo())
						&& r.requerCredencial()));

				byte[] conteudo = "documento da API".getBytes(StandardCharsets.UTF_8);
				char[] credencial = CertificadoTestFactory.SENHA.clone();
				ResultadoAssinatura resultado = api.assinar(conteudo,
						OpcoesAssinatura.builder(id).nomeArquivo("contrato.pdf").build(),
						solicitacao -> {
							assertEquals("A1", solicitacao.tipo());
							return credencial;
						});

				assertTrue(resultado.ok(), () -> "erros: " + resultado.erros());
				assertEquals(id, resultado.certificado().id());
				assertEquals(2, resultado.assinaturas().size());
				assertTrue(Arrays.equals(new char[credencial.length], credencial));

				String base64Anexada = resultado.assinaturas().stream()
						.filter(a -> "ATTACHED".equals(a.tipo())).findFirst().orElseThrow().base64();
				byte[] cmsAnexado = Base64.getDecoder().decode(base64Anexada);
				ResultadoValidacao validacaoAnexada = api.validar(null, cmsAnexado, TipoAssinatura.ATTACHED);
				assertTrue(validacaoAnexada.valido());
				assertEquals("ATTACHED", validacaoAnexada.tipo());

				String base64Destacada = resultado.assinaturas().stream()
						.filter(a -> "DETACHED".equals(a.tipo())).findFirst().orElseThrow().base64();
				byte[] cmsDestacado = Base64.getDecoder().decode(base64Destacada);
				ResultadoValidacao validacaoDestacada = api.validar(conteudo, cmsDestacado,
						TipoAssinatura.DETACHED);
				assertTrue(validacaoDestacada.valido());
				assertNotNull(validacaoDestacada.assinaturas().get(0).certificado());
			} finally {
				context.close();
			}
		}
	}

	@Test
	void deveRetornarErroAmigavelSemCredencialOuCertificadoInvalido() throws Exception {
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoContext context = CertificadoContext.criar(services);
			try {
				CertificadoDigitalApi api = context.api();
				ResultadoAssinatura semCertificado = api.assinar("abc".getBytes(StandardCharsets.UTF_8),
						OpcoesAssinatura.padrao(""), ProvedorCredenciais.vazio());
				assertFalse(semCertificado.ok());
				assertFalse(semCertificado.erros().isEmpty());

				ResultadoAssinatura invalido = api.assinar("abc".getBytes(StandardCharsets.UTF_8),
						OpcoesAssinatura.padrao("a1:999"), solicitacao -> CertificadoTestFactory.SENHA.clone());
				assertFalse(invalido.ok());
				assertTrue(invalido.erros().stream().anyMatch(e -> e.contains("não encontrado")));
			} finally {
				context.close();
			}
		}
	}

	@Test
	void providerDeveRegistrarERemoverApi() {
		CertificadoDigitalApi api = new CertificadoDigitalApi() {
			@Override
			public ResultadoAssinatura assinar(byte[] conteudo, OpcoesAssinatura opcoes,
					ProvedorCredenciais credenciais) {
				return null;
			}

			@Override
			public ResultadoValidacao validar(byte[] conteudo, byte[] assinatura, TipoAssinatura tipo) {
				return null;
			}

			@Override
			public List<CertificadoRegistrado> listarCertificadosRegistrados() {
				return List.of();
			}
		};
		CertificadoDigitalApiProvider.register(api);
		assertTrue(CertificadoDigitalApiProvider.get().orElse(null) == api);
		CertificadoDigitalApiProvider.unregister(api);
		assertTrue(CertificadoDigitalApiProvider.get().isEmpty());
	}
}
