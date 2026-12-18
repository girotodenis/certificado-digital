package com.dsg.nexusmod.certificado.extension;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.certificado.CertificadoContext;
import com.dsg.nexusmod.certificado.api.CertificadoDigitalApiProvider;
import com.dsg.nexusmod.certificado.ui.CertificadoController;
import com.dsg.nexusmod.certificado.ui.ServicoRestController;
import com.dsg.nexusmod.di.Inject;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.ui.ScreenDefinition;
import com.dsg.nexusmod.ui.ScreenProvider;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnInit;

/**
 * Contribui a tela central "Certificado Digital".
 */
@Extension
public class CertificadoScreenProvider implements ScreenProvider {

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
	public List<ScreenDefinition> screens() {
		return List.of(
				ScreenDefinition.builder()
						.id("certificado-digital.certificado")
						.title("Certificado Digital")
						.group("Certificado Digital")
						.order(10)
						.iconDescription("FileChooser.detailsViewIcon")
						.factory(() -> new CertificadoController(contexto()))
						.build(),
				ScreenDefinition.builder()
						.id("certificado-digital.servico-rest")
						.title("Serviço REST")
						.group("Certificado Digital")
						.order(20)
						.iconDescription("FileChooser.detailsViewIcon")
						.factory(() -> new ServicoRestController(contexto()))
						.build());
	}
}
