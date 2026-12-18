package com.dsg.nexusmod.certificado.ui;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import javax.swing.JPanel;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.certificado.CertificadoContext;
import com.dsg.nexusmod.certificado.support.TestPluginServices;

class ServicoRestUiSmokeTest {

	@TempDir
	Path tempDir;

	@Test
	void deveConstruirTelaEExecutarCicloDeVida() {
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoContext context = CertificadoContext.criar(services);
			try {
				ServicoRestController controller = new ServicoRestController(context);
				JPanel panel = controller.getPanel();
				assertNotNull(panel);
				assertTrue(panel instanceof ServicoRestPanel);

				controller.onInit(null);
				controller.onChange(null);
				controller.onHide();
				controller.onDispose();
			} finally {
				context.close();
			}
		}
	}
}
