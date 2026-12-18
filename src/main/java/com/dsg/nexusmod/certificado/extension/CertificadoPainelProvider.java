package com.dsg.nexusmod.certificado.extension;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.certificado.CertificadoContext;
import com.dsg.nexusmod.certificado.api.CertificadoDigitalApiProvider;
import com.dsg.nexusmod.certificado.ui.CertificadoFlutuanteController;
import com.dsg.nexusmod.di.Inject;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.ui.SidePanelDefinition;
import com.dsg.nexusmod.ui.SidePanelMode;
import com.dsg.nexusmod.ui.SidePanelProvider;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnInit;

/**
 * Contribui o painel flutuante OVERLAY do Certificado Digital.
 */
@Extension
public class CertificadoPainelProvider implements SidePanelProvider {

	public static final String PAINEL_ID = "certificado-digital.painel";
	public static final String ICONE = "FileChooser.detailsViewIcon";

	@Inject
	private PluginServices services;

	private CertificadoContext context;

	@OnInit
	void onInit() {
		if (services != null) {
			context = CertificadoContext.obterOuCriar(services);
		}
	}

	@OnDispose
	void onDispose() {
		if (context != null) {
			CertificadoContext.liberar(services, context);
			context = null;
		} else {
			CertificadoDigitalApiProvider.unregister(null);
		}
	}

	private CertificadoContext contexto() {
		if (context == null || context.isClosed()) {
			if (services == null) {
				throw new IllegalStateException("Serviços do plugin Certificado Digital não disponíveis.");
			}
			context = CertificadoContext.obterOuCriar(services);
		}
		return context;
	}

	@Override
	public List<SidePanelDefinition> sidePanels() {
		return List.of(SidePanelDefinition.builder()
				.id(PAINEL_ID)
				.title("Certificado Digital")
				.iconDescription(ICONE)
				.mode(SidePanelMode.OVERLAY)
				.preferredWidth(900)
				.minWidth(520)
				.maxWidth(1600)
				.collapsible(true)
				.startCollapsed(false)
				.order(30)
				.factory(() -> new CertificadoFlutuanteController(contexto()))
				.build());
	}
}
