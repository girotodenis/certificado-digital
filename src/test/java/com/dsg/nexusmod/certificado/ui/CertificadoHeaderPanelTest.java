package com.dsg.nexusmod.certificado.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.certificado.CertificadoContext;
import com.dsg.nexusmod.certificado.certificado.CertificadoListado;
import com.dsg.nexusmod.certificado.certificado.SelecaoCertificado;
import com.dsg.nexusmod.certificado.driver.A1Registro;
import com.dsg.nexusmod.certificado.support.CertificadoTestFactory;
import com.dsg.nexusmod.certificado.support.CertificadoTestFactory.CertificadoGerado;
import com.dsg.nexusmod.certificado.support.TestPluginServices;

class CertificadoHeaderPanelTest {

	@TempDir
	Path tempDir;

	@Test
	void deveExibirNomeECpfDoCertificadoPadraoAposDesbloqueio() throws Exception {
		CertificadoGerado gerado = CertificadoTestFactory.gerarCertificadoValido("MARIA DA SILVA", "12345678901");
		Path arquivo = CertificadoTestFactory.gravarKeystore(tempDir.resolve("header.p12"), "PKCS12", gerado,
				CertificadoTestFactory.SENHA);
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoContext context = CertificadoContext.criar(services);
			try {
				A1Registro registro = context.a1Service().importar(arquivo, "Certificado Header");
				List<CertificadoListado> lista = context.certificadoManager().listarA1(registro,
						CertificadoTestFactory.SENHA.clone());
				SelecaoCertificado selecao = SelecaoCertificado.a1(registro, lista.get(0).alias(),
						lista.get(0).info());

				CertificadoHeaderPanel painel = new CertificadoHeaderPanel(context.sessaoCertificado());
				assertFalse(painel.isVisible());

				context.sessaoCertificado().definirPadrao(selecao, CertificadoTestFactory.SENHA.clone());
				SwingUtilities.invokeAndWait(() -> {
				});

				assertTrue(painel.isVisible());
				assertEquals("MARIA DA SILVA", painel.nomeExibido());
				assertEquals("CPF: 123.456.789-01", painel.documentoExibido());

				context.sessaoCertificado().removerPadrao();
				SwingUtilities.invokeAndWait(() -> {
				});
				assertFalse(painel.isVisible());
				assertEquals("", painel.nomeExibido());
				painel.dispose();
			} finally {
				context.close();
			}
		}
	}
}
