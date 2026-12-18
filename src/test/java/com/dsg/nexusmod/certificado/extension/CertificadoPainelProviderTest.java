package com.dsg.nexusmod.certificado.extension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.certificado.CertificadoContext;
import com.dsg.nexusmod.certificado.support.TestPluginServices;
import com.dsg.nexusmod.certificado.ui.CertificadoFlutuanteController;
import com.dsg.nexusmod.certificado.ui.CertificadoFlutuantePanel;
import com.dsg.nexusmod.certificado.ui.CertificadoUiState;
import com.dsg.nexusmod.ui.SidePanelDefinition;
import com.dsg.nexusmod.ui.SidePanelMode;

class CertificadoPainelProviderTest {

	@TempDir
	Path tempDir;

	@Test
	void deveContribuirPainelOverlayEFactoryCriarController() throws Exception {
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoPainelProvider provider = new CertificadoPainelProvider();
			inject(provider, "services", services);
			invoke(provider, "onInit");

			List<SidePanelDefinition> panels = provider.sidePanels();
			assertEquals(1, panels.size());
			SidePanelDefinition def = panels.get(0);
			assertEquals(CertificadoPainelProvider.PAINEL_ID, def.id());
			assertEquals("Certificado Digital", def.title());
			assertEquals(CertificadoPainelProvider.ICONE, def.iconDescription());
			assertEquals(SidePanelMode.OVERLAY, def.mode());
			assertEquals(900, def.preferredWidth());
			assertEquals(520, def.minWidth());
			assertEquals(1600, def.maxWidth());
			assertTrue(def.collapsible());
			assertFalse(def.startCollapsed());
			assertEquals(30, def.order());

			Object created = def.create();
			assertNotNull(created);
			assertTrue(created instanceof CertificadoFlutuanteController);
			CertificadoFlutuanteController controller = (CertificadoFlutuanteController) created;
			assertTrue(controller.getPanel() instanceof CertificadoFlutuantePanel);

			controller.onInit(null);
			controller.onChange(null);
			assertTrue(CertificadoUiState.from(services).isPainelAberto());
			controller.onHide();
			assertFalse(CertificadoUiState.from(services).isPainelAberto());
			controller.onDispose();

			CertificadoContext context = CertificadoContext.obterOuCriar(services);
			assertFalse(context.isClosed());

			invoke(provider, "onDispose");
			assertTrue(context.isClosed());
		}
	}

	private static void inject(Object target, String name, Object value) throws Exception {
		Field field = target.getClass().getDeclaredField(name);
		field.setAccessible(true);
		field.set(target, value);
	}

	private static void invoke(Object target, String name) throws Exception {
		Method method = target.getClass().getDeclaredMethod(name);
		method.setAccessible(true);
		method.invoke(target);
	}
}
