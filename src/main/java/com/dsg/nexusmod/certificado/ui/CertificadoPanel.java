package com.dsg.nexusmod.certificado.ui;

import java.awt.BorderLayout;

import javax.swing.JPanel;
import javax.swing.JTabbedPane;

import com.dsg.nexusmod.controller.UiHost;

/**
 * Painel raiz da tela Certificado Digital com as três abas funcionais.
 */
public class CertificadoPanel extends JPanel {

	private static final long serialVersionUID = 1L;

	private final transient SelecaoCertificadoPanel selecaoPanel;
	private final transient AssinaturaPanel assinaturaPanel;
	private final transient ValidacaoPanel validacaoPanel;

	public CertificadoPanel(SelecaoCertificadoPanel selecaoPanel, AssinaturaPanel assinaturaPanel,
			ValidacaoPanel validacaoPanel) {
		this.selecaoPanel = selecaoPanel;
		this.assinaturaPanel = assinaturaPanel;
		this.validacaoPanel = validacaoPanel;

		UiSupport.configureHeader(this, "Certificado Digital",
				"Gerencie certificados A1 e drivers PKCS#11 (A3), assine arquivos nos formatos "
						+ "anexado (.p7m) e destacado (.p7s) e valide assinaturas CMS.");
		JTabbedPane abas = new JTabbedPane();
		abas.addTab("Dispositivos/Certificados", selecaoPanel);
		abas.addTab("Assinar arquivo", assinaturaPanel);
		abas.addTab("Validar assinatura", validacaoPanel);
		add(abas, BorderLayout.CENTER);
	}

	void ativar(UiHost host) {
		selecaoPanel.ativar(host);
		assinaturaPanel.ativar(host);
		validacaoPanel.ativar(host);
	}

	void onShow() {
		selecaoPanel.onShow();
		assinaturaPanel.onShow();
	}

	void cancelarTarefas() {
		selecaoPanel.cancelarTarefas();
		assinaturaPanel.cancelarTarefas();
		validacaoPanel.cancelarTarefas();
	}

	void dispose() {
		selecaoPanel.dispose();
		assinaturaPanel.dispose();
		validacaoPanel.dispose();
	}
}
