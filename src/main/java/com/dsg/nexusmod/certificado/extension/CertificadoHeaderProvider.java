package com.dsg.nexusmod.certificado.extension;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.certificado.CertificadoContext;
import com.dsg.nexusmod.certificado.api.CertificadoDigitalApiProvider;
import com.dsg.nexusmod.certificado.ui.CertificadoHeaderPanel;
import com.dsg.nexusmod.di.Inject;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.ui.HeaderContributionDefinition;
import com.dsg.nexusmod.ui.HeaderContributionProvider;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnInit;

/**
 * Contribui o painel de certificado (nome/CPF e desbloqueio inicial) ao
 * cabeçalho da aplicação.
 */
@Extension
public class CertificadoHeaderProvider implements HeaderContributionProvider {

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
	public List<HeaderContributionDefinition> headerContributions() {
		CertificadoContext contexto = contexto();
		return List.of(HeaderContributionDefinition.builder()
				.id("certificado-digital.header")
				.title("Certificado Digital")
				.order(20)
				.factory(() -> new CertificadoHeaderPanel(contexto.sessaoCertificado()))
				.disposer(objeto -> {
					if (objeto instanceof CertificadoHeaderPanel painel) {
						painel.dispose();
					}
				})
				.build());
	}
}
