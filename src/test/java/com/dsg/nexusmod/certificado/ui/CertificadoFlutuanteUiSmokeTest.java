package com.dsg.nexusmod.certificado.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.nio.file.Path;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.certificado.CertificadoContext;
import com.dsg.nexusmod.certificado.certificado.SelecaoCertificado;
import com.dsg.nexusmod.certificado.support.TestPluginServices;
import com.dsg.nexusmod.controller.UiHost;

class CertificadoFlutuanteUiSmokeTest {

	@TempDir
	Path tempDir;

	@Test
	void deveConstruirPainelComAbasEsemCabecalhosDuplicados() {
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoContext context = CertificadoContext.criar(services);
			try {
				CertificadoFlutuanteController controller = new CertificadoFlutuanteController(context);
				JPanel panel = controller.getPanel();
				assertNotNull(panel);

				JTabbedPane abas = encontrarAbas(panel);
				assertNotNull(abas);
				assertEquals(2, abas.getTabCount());
				assertEquals(CertificadoFlutuantePanel.ABA_DISPOSITIVOS, abas.getTitleAt(0));
				assertEquals(CertificadoFlutuantePanel.ABA_SERVICO, abas.getTitleAt(1));
				assertTrue(abas.getComponentAt(0) instanceof SelecaoCertificadoPanel);
				assertTrue(abas.getComponentAt(1) instanceof ServicoRestPanel);
				assertFalse(contemLabel(panel, "Serviço REST"));
			} finally {
				context.close();
			}
		}
	}

	@Test
	void deveExecutarCicloDeVidaSemFecharContexto() {
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoContext context = CertificadoContext.criar(services);
			try {
				HostFalso host = new HostFalso();
				CertificadoFlutuanteController controller = new CertificadoFlutuanteController(context);
				controller.onInit(host);
				controller.onChange(host);
				assertTrue(CertificadoUiState.from(services).isPainelAberto());
				assertTrue(host.refreshCount >= 1);

				controller.onHide();
				assertFalse(CertificadoUiState.from(services).isPainelAberto());
				controller.onDispose();
				assertFalse(context.isClosed());

				CertificadoFlutuanteController reaberto = new CertificadoFlutuanteController(context);
				reaberto.onInit(host);
				reaberto.onChange(host);
				assertTrue(CertificadoUiState.from(services).isPainelAberto());
				reaberto.onHide();
				reaberto.onDispose();
			} finally {
				context.close();
			}
		}
	}

	@Test
	void deveCompartilharSelecaoEntrePainelFlutuanteETelaCentral() throws Exception {
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoContext context = CertificadoContext.criar(services);
			try {
				new CertificadoFlutuantePanel(context);
				SelecaoCertificado selecao = SelecaoCertificado.windowsMy("alias", null);
				context.selecaoModel().set(selecao);

				CertificadoController central = new CertificadoController(context);
				AssinaturaPanel assinatura = encontrarComponente(central.getPanel(), AssinaturaPanel.class);
				assertNotNull(assinatura);
				assinatura.ativar(null);
				java.lang.reflect.Field lblField = AssinaturaPanel.class.getDeclaredField("lblSelecao");
				lblField.setAccessible(true);
				JLabel lblSelecao = (JLabel) lblField.get(assinatura);
				assertEquals(selecao.rotulo(), lblSelecao.getText());
			} finally {
				context.close();
			}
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

	private static boolean contemLabel(Component component, String texto) {
		if (component instanceof JLabel label && texto.equals(label.getText())) {
			return true;
		}
		if (component instanceof Container container) {
			for (Component child : container.getComponents()) {
				if (contemLabel(child, texto)) {
					return true;
				}
			}
		}
		return false;
	}

	private static <T> T encontrarComponente(Component component, Class<T> tipo) {
		if (tipo.isInstance(component)) {
			return tipo.cast(component);
		}
		if (component instanceof Container container) {
			for (Component child : container.getComponents()) {
				T found = encontrarComponente(child, tipo);
				if (found != null) {
					return found;
				}
			}
		}
		return null;
	}

	private static final class HostFalso implements UiHost {
		private int refreshCount;

		@Override
		public void refreshFooterActions() {
			refreshCount++;
		}
	}
}
