package com.dsg.nexusmod.certificado.ui;

import java.awt.BorderLayout;

import javax.swing.JPanel;
import javax.swing.JTabbedPane;

import com.dsg.nexusmod.controller.UiHost;

/**
 * Painel raiz da tela Certificado Digital com as abas de assinatura e
 * validação.
 */
public class CertificadoPanel extends JPanel {

	private static final long serialVersionUID = 1L;

	private final transient AssinaturaPanel assinaturaPanel;
	private final transient ValidacaoPanel validacaoPanel;

	public CertificadoPanel(AssinaturaPanel assinaturaPanel, ValidacaoPanel validacaoPanel) {
		this.assinaturaPanel = assinaturaPanel;
		this.validacaoPanel = validacaoPanel;

		UiSupport.configureHeader(this, "Certificado Digital",
				"Assine arquivos nos formatos anexado (.p7m) e destacado (.p7s) e valide assinaturas CMS. "
						+ "Gerencie certificados A1/A3 e o serviço REST pelo ícone no rodapé.");
		JTabbedPane abas = new JTabbedPane();
		abas.addTab("Assinar arquivo", assinaturaPanel);
		abas.addTab("Validar assinatura", validacaoPanel);
		add(abas, BorderLayout.CENTER);
	}

	void ativar(UiHost host) {
		assinaturaPanel.ativar(host);
		validacaoPanel.ativar(host);
	}

	void onShow() {
		assinaturaPanel.onShow();
	}

	void cancelarTarefas() {
		assinaturaPanel.cancelarTarefas();
		validacaoPanel.cancelarTarefas();
	}

	void dispose() {
		assinaturaPanel.dispose();
		validacaoPanel.dispose();
	}
}
