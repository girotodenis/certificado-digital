package com.dsg.nexusmod.certificado.ui;

import java.awt.BorderLayout;

import javax.swing.JPanel;
import javax.swing.JTabbedPane;

import com.dsg.nexusmod.certificado.CertificadoContext;
import com.dsg.nexusmod.controller.UiHost;

/**
 * Painel raiz do painel flutuante do Certificado Digital com abas para
 * dispositivos/certificados e serviço REST.
 */
public class CertificadoFlutuantePanel extends JPanel {

	private static final long serialVersionUID = 1L;

	public static final String ABA_DISPOSITIVOS = "Dispositivos/Certificados";
	public static final String ABA_SERVICO = "Serviço / Certificado HTTPS";

	private final transient SelecaoCertificadoPanel selecaoPanel;
	private final transient ServicoRestPanel servicoPanel;

	public CertificadoFlutuantePanel(CertificadoContext context) {
		this.selecaoPanel = new SelecaoCertificadoPanel(context, context.selecaoModel());
		this.servicoPanel = new ServicoRestPanel(context, true);

		setLayout(new BorderLayout());
		JTabbedPane abas = new JTabbedPane();
		abas.addTab(ABA_DISPOSITIVOS, selecaoPanel);
		abas.addTab(ABA_SERVICO, servicoPanel);
		add(abas, BorderLayout.CENTER);
	}

	void ativar(UiHost host) {
		selecaoPanel.ativar(host);
		servicoPanel.ativar(host);
	}

	void onShow() {
		selecaoPanel.onShow();
		servicoPanel.onShow();
	}

	void cancelarTarefas() {
		selecaoPanel.cancelarTarefas();
		servicoPanel.cancelarTarefas();
	}

	void dispose() {
		selecaoPanel.dispose();
		servicoPanel.dispose();
	}
}
