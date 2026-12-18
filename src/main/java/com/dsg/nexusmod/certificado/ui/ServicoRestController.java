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
 * Controller da tela central Serviço REST.
 */
public class ServicoRestController implements ControllerContent<JPanel> {

	private final ServicoRestPanel root;

	public ServicoRestController(CertificadoContext context) {
		this.root = new ServicoRestPanel(context);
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
