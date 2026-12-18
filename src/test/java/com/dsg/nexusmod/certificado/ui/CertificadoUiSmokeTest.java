package com.dsg.nexusmod.certificado.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.List;

import javax.swing.JPanel;
import javax.swing.JTabbedPane;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.certificado.CertificadoContext;
import com.dsg.nexusmod.certificado.api.CertificadoDigitalApiProvider;
import com.dsg.nexusmod.certificado.extension.CertificadoHeaderProvider;
import com.dsg.nexusmod.certificado.extension.CertificadoScreenProvider;
import com.dsg.nexusmod.certificado.support.TestPluginServices;
import com.dsg.nexusmod.ui.HeaderContributionDefinition;
import com.dsg.nexusmod.ui.ScreenDefinition;

class CertificadoUiSmokeTest {

	@TempDir
	Path tempDir;

	@Test
	void deveConstruirControllerComDuasAbasEExecutarCicloDeVida() throws Exception {
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoContext context = CertificadoContext.criar(services);
			CertificadoController controller = new CertificadoController(context);
			JPanel panel = controller.getPanel();
			assertNotNull(panel);
			JTabbedPane abas = encontrarAbas(panel);
			assertNotNull(abas);
			assertEquals(2, abas.getTabCount());
			assertEquals("Assinar arquivo", abas.getTitleAt(0));
			assertEquals("Validar assinatura", abas.getTitleAt(1));

			controller.onInit(null);
			controller.onChange(null);
			controller.onHide();
			controller.onDispose();
			context.close();
		}
	}

	@Test
	void screenProviderDeveCriarTelaERegistrarApi() throws Exception {
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoScreenProvider provider = new CertificadoScreenProvider();
			Field field = CertificadoScreenProvider.class.getDeclaredField("services");
			field.setAccessible(true);
			field.set(provider, services);
			Method onInit = CertificadoScreenProvider.class.getDeclaredMethod("onInit");
			onInit.setAccessible(true);
			onInit.invoke(provider);

			List<ScreenDefinition> screens = provider.screens();
			assertEquals(1, screens.size());
			ScreenDefinition screen = screens.get(0);
			assertEquals("certificado-digital.certificado", screen.id());
			assertEquals("Certificado Digital", screen.title());
			assertEquals("Certificado Digital", screen.group());
			assertTrue(CertificadoDigitalApiProvider.get().isPresent());
			Object created = screen.create();
			assertTrue(created instanceof CertificadoController);

			Method onDispose = CertificadoScreenProvider.class.getDeclaredMethod("onDispose");
			onDispose.setAccessible(true);
			onDispose.invoke(provider);
			assertTrue(CertificadoDigitalApiProvider.get().isEmpty());
		}
	}

	@Test
	void headerProviderDeveContribuirPainelECompartilharContexto() throws Exception {
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoHeaderProvider provider = new CertificadoHeaderProvider();
			Field field = CertificadoHeaderProvider.class.getDeclaredField("services");
			field.setAccessible(true);
			field.set(provider, services);
			Method onInit = CertificadoHeaderProvider.class.getDeclaredMethod("onInit");
			onInit.setAccessible(true);
			onInit.invoke(provider);

			List<HeaderContributionDefinition> contribuicoes = provider.headerContributions();
			assertEquals(1, contribuicoes.size());
			HeaderContributionDefinition definicao = contribuicoes.get(0);
			assertEquals("certificado-digital.header", definicao.id());
			assertEquals("Certificado Digital", definicao.title());
			Object criado = definicao.factory().get();
			assertTrue(criado instanceof CertificadoHeaderPanel);
			assertTrue(CertificadoDigitalApiProvider.get().isPresent());
			definicao.disposer().accept(criado);

			Method onDispose = CertificadoHeaderProvider.class.getDeclaredMethod("onDispose");
			onDispose.setAccessible(true);
			onDispose.invoke(provider);
			assertTrue(CertificadoDigitalApiProvider.get().isEmpty());
		}
	}

	private static JTabbedPane encontrarAbas(Component component) {
		if (component instanceof JTabbedPane tabs) {
			return tabs;
		}
		if (component instanceof Container container) {
			for (Component child : container.getComponents()) {
				JTabbedPane found = encontrarAbas(child);
				if (found != null) {
					return found;
				}
			}
		}
		return null;
	}
}
