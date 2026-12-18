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
 * Controller do painel flutuante OVERLAY do Certificado Digital. O contexto do
 * plugin não é liberado no descarte do painel, pois o OVERLAY é recriado a cada
 * abertura.
 */
public class CertificadoFlutuanteController implements ControllerContent<JPanel> {

	private final CertificadoUiState uiState;
	private final CertificadoFlutuantePanel root;
	private transient UiHost host;

	public CertificadoFlutuanteController(CertificadoContext context) {
		this.uiState = CertificadoUiState.from(context.services());
		this.root = new CertificadoFlutuantePanel(context);
	}

	@Override
	public JPanel getPanel() {
		return root;
	}

	@OnInit
	public void onInit(UiHost host) {
		this.host = host;
		root.ativar(host);
	}

	@OnChange
	public void onChange(UiHost host) {
		this.host = host;
		root.ativar(host);
		root.onShow();
		uiState.setPainelAberto(true);
		refreshFooter();
	}

	@OnHide
	public void onHide() {
		root.cancelarTarefas();
		uiState.setPainelAberto(false);
		refreshFooter();
	}

	@OnDispose
	public void onDispose() {
		root.dispose();
		uiState.setPainelAberto(false);
		refreshFooter();
		host = null;
	}

	private void refreshFooter() {
		if (host != null) {
			host.refreshFooterActions();
		}
	}
}
