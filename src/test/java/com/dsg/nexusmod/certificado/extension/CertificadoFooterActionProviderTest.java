package com.dsg.nexusmod.certificado.extension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.certificado.support.TestPluginServices;
import com.dsg.nexusmod.controller.UiHost;
import com.dsg.nexusmod.ui.FooterActionDefinition;

class CertificadoFooterActionProviderTest {

	@TempDir
	Path tempDir;

	@Test
	void deveDefinirAcaoDeRodapeETogglePainel() throws Exception {
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoFooterActionProvider provider = new CertificadoFooterActionProvider();
			inject(provider, "services", services);

			List<FooterActionDefinition> actions = provider.footerActions();
			assertEquals(1, actions.size());
			FooterActionDefinition action = actions.get(0);
			assertEquals(CertificadoFooterActionProvider.ID, action.id());
			assertEquals("Abrir/fechar painel Certificado Digital", action.tooltip());
			assertEquals(CertificadoPainelProvider.ICONE, action.iconDescription());
			assertEquals(30, action.order());
			assertFalse(action.active());

			HostFalso host = new HostFalso();
			action.onAction(host);
			assertEquals(CertificadoPainelProvider.PAINEL_ID, host.toggledId);
			assertEquals(1, host.refreshCount);
			assertTrue(action.active());

			action.onAction(host);
			assertEquals(CertificadoPainelProvider.PAINEL_ID, host.toggledId);
			assertEquals(2, host.refreshCount);
			assertFalse(action.active());
		}
	}

	private static void inject(Object target, String name, Object value) throws Exception {
		Field field = target.getClass().getDeclaredField(name);
		field.setAccessible(true);
		field.set(target, value);
	}

	private static final class HostFalso implements UiHost {
		private String toggledId;
		private int refreshCount;

		@Override
		public void toggleSidePanel(String id) {
			toggledId = id;
		}

		@Override
		public void refreshFooterActions() {
			refreshCount++;
		}
	}
}
