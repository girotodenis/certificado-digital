package com.dsg.nexusmod.certificado.certificado;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.certificado.CertificadoContext;
import com.dsg.nexusmod.certificado.api.OpcoesAssinatura;
import com.dsg.nexusmod.certificado.api.ProvedorCredenciais;
import com.dsg.nexusmod.certificado.api.ResultadoAssinatura;
import com.dsg.nexusmod.certificado.driver.A1Registro;
import com.dsg.nexusmod.certificado.settings.CertificadoSettings;
import com.dsg.nexusmod.certificado.support.CertificadoTestFactory;
import com.dsg.nexusmod.certificado.support.CertificadoTestFactory.CertificadoGerado;
import com.dsg.nexusmod.certificado.support.TestPluginServices;

class SessaoCertificadoTest {

	@TempDir
	Path tempDir;

	@Test
	void deveDefinirPadraoDesbloquearNaEntradaEReutilizarCredencialNaApi() throws Exception {
		CertificadoGerado gerado = CertificadoTestFactory.gerarCertificadoValido("TITULAR PADRAO", "12345678901");
		Path arquivo = CertificadoTestFactory.gravarKeystore(tempDir.resolve("padrao.p12"), "PKCS12", gerado,
				CertificadoTestFactory.SENHA);

		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoContext context = CertificadoContext.criar(services);
			SelecaoCertificado selecao;
			try {
				A1Registro registro = context.a1Service().importar(arquivo, "Certificado Padrão");
				selecao = selecaoA1(context, registro);
				context.sessaoCertificado().definirPadrao(selecao, CertificadoTestFactory.SENHA.clone());

				assertEquals("a1:" + registro.id(), services.settingsConcrete().get(
						CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_CERTIFICADO_PADRAO, ""));
				assertEquals(CertificadoTestFactory.ALIAS, services.settingsConcrete().get(
						CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_CERTIFICADO_PADRAO_ALIAS, ""));
				assertTrue(context.sessaoCertificado().estaDesbloqueado());
				assertEquals("TITULAR PADRAO", context.sessaoCertificado().selecaoAtual().orElseThrow()
						.snapshot().titular());
				assertEquals("12345678901", context.sessaoCertificado().selecaoAtual().orElseThrow()
						.snapshot().pessoa().cpf());

				char[] primeira = context.sessaoCertificado().credencialPara(selecao);
				assertNotNull(primeira);
				char[] esperado = CertificadoTestFactory.SENHA.clone();
				assertArrayEquals(esperado, primeira);
				primeira[0] = 'x';
				char[] segunda = context.sessaoCertificado().credencialPara(selecao);
				assertArrayEquals(esperado, segunda);
			} finally {
				context.close();
			}

			CertificadoContext reiniciado = CertificadoContext.criar(services);
			try {
				assertFalse(reiniciado.sessaoCertificado().estaDesbloqueado());
				assertTrue(reiniciado.sessaoCertificado().temPadraoConfigurado());
				assertTrue(reiniciado.sessaoCertificado().padraoDisponivel());

				assertThrows(CertificadoException.class,
						() -> reiniciado.sessaoCertificado().desbloquearPadrao("senha-errada".toCharArray()));
				assertFalse(reiniciado.sessaoCertificado().estaDesbloqueado());

				reiniciado.sessaoCertificado().desbloquearPadrao(CertificadoTestFactory.SENHA.clone());
				assertTrue(reiniciado.sessaoCertificado().estaDesbloqueado());
				assertEquals(selecao.idApi(), reiniciado.sessaoCertificado().selecaoAtual().orElseThrow().idApi());

				ResultadoAssinatura resultado = reiniciado.api().assinar(
						"conteudo".getBytes(StandardCharsets.UTF_8),
						OpcoesAssinatura.builder(selecao.idApi()).nomeArquivo("doc.txt").build(),
						ProvedorCredenciais.vazio());
				assertTrue(resultado.ok(), () -> "erros: " + resultado.erros());
			} finally {
				reiniciado.close();
			}
		}
	}

	@Test
	void deveRestaurarPadraoAnteriorQuandoSenhaForInvalidaERemoverAoExcluirCertificado() throws Exception {
		CertificadoGerado gerado = CertificadoTestFactory.gerarCertificadoValido("TITULAR REMOCAO", null);
		Path arquivo = CertificadoTestFactory.gravarKeystore(tempDir.resolve("remocao.p12"), "PKCS12", gerado,
				CertificadoTestFactory.SENHA);
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoContext context = CertificadoContext.criar(services);
			try {
				A1Registro registro = context.a1Service().importar(arquivo, "Certificado Remoção");
				SelecaoCertificado selecao = selecaoA1(context, registro);
				assertThrows(CertificadoException.class,
						() -> context.sessaoCertificado().definirPadrao(selecao, "errada".toCharArray()));
				assertFalse(context.sessaoCertificado().temPadraoConfigurado());
				assertFalse(context.sessaoCertificado().estaDesbloqueado());

				context.sessaoCertificado().definirPadrao(selecao, CertificadoTestFactory.SENHA.clone());
				assertTrue(context.sessaoCertificado().temPadraoConfigurado());
				context.sessaoCertificado().removerPadraoSeId("a1:" + registro.id());
				assertFalse(context.sessaoCertificado().temPadraoConfigurado());
				assertFalse(context.sessaoCertificado().estaDesbloqueado());
			} finally {
				context.close();
			}
		}
	}

	@Test
	void deveInformarPadraoA3IndisponivelSemToken() throws Exception {
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoContext context = CertificadoContext.criar(services);
			try {
				services.settingsConcrete().set(CertificadoSettings.NAMESPACE,
						CertificadoSettings.KEY_CERTIFICADO_PADRAO, "a3:999");
				assertTrue(context.sessaoCertificado().temPadraoConfigurado());
				assertFalse(context.sessaoCertificado().padraoDisponivel());
				CertificadoException erro = assertThrows(CertificadoException.class,
						() -> context.sessaoCertificado().desbloquearPadrao("1234".toCharArray()));
				assertTrue(erro.getMessage().contains("Driver PKCS#11 padrão não encontrado"));
			} finally {
				context.close();
			}
		}
	}

	@Test
	void deveAtivarSelecaoAutenticadaComoPadraoSemReabrirCertificado() throws Exception {
		CertificadoGerado gerado = CertificadoTestFactory.gerarCertificadoValido("TITULAR SELECAO", "12345678901");
		Path arquivo = CertificadoTestFactory.gravarKeystore(tempDir.resolve("selecao.p12"), "PKCS12", gerado,
				CertificadoTestFactory.SENHA);
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoContext context = CertificadoContext.criar(services);
			try {
				A1Registro registro = context.a1Service().importar(arquivo, "Certificado Seleção");
				SelecaoCertificado selecao = selecaoA1(context, registro);
				context.sessaoCertificado().ativarSelecaoAutenticada(selecao,
						CertificadoTestFactory.SENHA.clone());
				assertTrue(context.sessaoCertificado().estaDesbloqueado());
				assertEquals("a1:" + registro.id(), services.settingsConcrete().get(
						CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_CERTIFICADO_PADRAO, ""));
				assertTrue(context.sessaoCertificado().ehPadrao(selecao));
				assertNotNull(context.sessaoCertificado().credencialPara(selecao));
			} finally {
				context.close();
			}
		}
	}

	@Test
	void deveDesligarFallbackDeDriverPadraoQuandoConfiguracaoForLimpaExplicitamente() throws Exception {
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoContext context = CertificadoContext.criar(services);
			try {
				services.unitOfWorkConcrete().update(
						"INSERT INTO certificado_driver (nome, library_path, padrao, origem, criado_em) "
								+ "VALUES (?, ?, 1, 'MANUAL', ?)",
						"Token teste", "/tmp/token-teste.so", "2026-12-18T00:00:00Z");
				assertTrue(context.sessaoCertificado().temPadraoConfigurado());
				assertTrue(context.sessaoCertificado().idPadrao().startsWith("a3:"));
				assertTrue(context.sessaoCertificado().padraoDisponivel());
				services.settingsConcrete().set(CertificadoSettings.NAMESPACE,
						CertificadoSettings.KEY_CERTIFICADO_PADRAO, "");
				assertFalse(context.sessaoCertificado().temPadraoConfigurado());
				assertFalse(context.sessaoCertificado().padraoDisponivel());
			} finally {
				context.close();
			}
		}
	}

	private static SelecaoCertificado selecaoA1(CertificadoContext context, A1Registro registro) {
		List<CertificadoListado> lista = context.certificadoManager().listarA1(registro,
				CertificadoTestFactory.SENHA.clone());
		assertFalse(lista.isEmpty());
		CertificadoListado item = lista.get(0);
		return SelecaoCertificado.a1(registro, item.alias(), item.info());
	}
}
