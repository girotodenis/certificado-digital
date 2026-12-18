package com.dsg.nexusmod.certificado.extension;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.certificado.ui.CertificadoUiState;
import com.dsg.nexusmod.controller.UiHost;
import com.dsg.nexusmod.di.Inject;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.ui.FooterActionDefinition;
import com.dsg.nexusmod.ui.FooterActionProvider;

/**
 * Ação no rodapé que abre/fecha o painel flutuante do Certificado Digital.
 */
@Extension
public class CertificadoFooterActionProvider implements FooterActionProvider {

	public static final String ID = "certificado-digital.footer";

	@Inject
	private PluginServices services;

	@Override
	public List<FooterActionDefinition> footerActions() {
		FooterActionDefinition action = FooterActionDefinition.builder()
				.id(ID)
				.tooltip("Abrir/fechar painel Certificado Digital")
				.iconDescription(CertificadoPainelProvider.ICONE)
				.order(30)
				.active(() -> CertificadoUiState.from(services).isPainelAberto())
				.onAction(this::toggle)
				.build();
		return List.of(action);
	}

	private void toggle(UiHost host) {
		if (host == null) {
			return;
		}
		CertificadoUiState state = CertificadoUiState.from(services);
		state.setPainelAberto(!state.isPainelAberto());
		host.toggleSidePanel(CertificadoPainelProvider.PAINEL_ID);
		host.refreshFooterActions();
	}
}
