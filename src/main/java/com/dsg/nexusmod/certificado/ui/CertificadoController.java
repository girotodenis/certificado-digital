package com.dsg.nexusmod.certificado.ui;

import javax.swing.JPanel;

import com.dsg.nexusmod.certificado.CertificadoContext;
import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.controller.UiHost;
import com.dsg.nexusmod.ui.lifecycle.OnChange;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnHide;
import com.dsg.nexusmod.ui.lifecycle.OnInit;

/**
 * Controller da tela central Certificado Digital.
 */
public class CertificadoController implements ControllerContent<JPanel> {

	private final CertificadoPanel root;

	public CertificadoController(CertificadoContext context) {
		SelecaoModel selecaoModel = new SelecaoModel();
		SelecaoCertificadoPanel selecaoPanel = new SelecaoCertificadoPanel(context, selecaoModel);
		AssinaturaPanel assinaturaPanel = new AssinaturaPanel(context, selecaoModel);
		ValidacaoPanel validacaoPanel = new ValidacaoPanel(context);
		this.root = new CertificadoPanel(selecaoPanel, assinaturaPanel, validacaoPanel);
	}

	@Override
	public JPanel getPanel() {
		return root;
	}

	@OnInit
	public void onInit(UiHost host) {
		root.ativar(host);
	}

	@OnChange
	public void onChange(UiHost host) {
		root.ativar(host);
		root.onShow();
	}

	@OnHide
	public void onHide() {
		root.cancelarTarefas();
	}

	@OnDispose
	public void onDispose() {
		root.dispose();
	}
}
