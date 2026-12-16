package com.dsg.nexusmod.certificado.extension;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.certificado.CertificadoContext;
import com.dsg.nexusmod.certificado.api.CertificadoDigitalApiProvider;
import com.dsg.nexusmod.certificado.ui.CertificadoController;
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
		if (context == null && services != null) {
			context = CertificadoContext.criar(services);
			CertificadoDigitalApiProvider.register(context.api());
			try {
				services.scope().session().put(CertificadoContext.SESSION_KEY, context);
			} catch (RuntimeException e) {
				// sessão pode já estar encerrada durante o descarte
			}
		}
	}

	@OnDispose
	void onDispose() {
		if (context != null) {
			CertificadoDigitalApiProvider.unregister(context.api());
			try {
				if (services != null && services.scope() != null) {
					services.scope().session().put(CertificadoContext.SESSION_KEY, null);
				}
			} catch (RuntimeException e) {
				// sessão já encerrada
			}
			context.close();
			context = null;
		} else {
			CertificadoDigitalApiProvider.unregister(null);
		}
	}

	private CertificadoContext contexto() {
		if (context == null && services != null) {
			try {
				Object daSessao = services.scope().session().get(CertificadoContext.SESSION_KEY);
				if (daSessao instanceof CertificadoContext existente && !existente.isClosed()) {
					context = existente;
				}
			} catch (RuntimeException e) {
				// ignora e recria
			}
		}
		if (context == null) {
			onInit();
		}
		if (context == null) {
			throw new IllegalStateException("Serviços do plugin Certificado Digital não disponíveis.");
		}
		return context;
	}

	@Override
	public List<ScreenDefinition> screens() {
		return List.of(ScreenDefinition.builder()
				.id("certificado-digital.certificado")
				.title("Certificado Digital")
				.group("Certificado Digital")
				.order(10)
				.iconDescription("FileChooser.detailsViewIcon")
				.factory(() -> new CertificadoController(contexto()))
				.build());
	}
}
