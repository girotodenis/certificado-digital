package com.dsg.nexusmod.certificado.ui;

import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.osgi.PluginSession;

/**
 * Estado de UI do Certificado Digital compartilhado entre o painel flutuante e
 * a ação do rodapé. Vive no {@link PluginSession} do plugin, sem estado
 * estático.
 */
public final class CertificadoUiState {

	public static final String SESSION_KEY = "certificado-digital.ui-state";

	private volatile boolean painelAberto;

	public CertificadoUiState() {
	}

	public static CertificadoUiState from(PluginServices services) {
		if (services == null || services.scope() == null) {
			return new CertificadoUiState();
		}
		try {
			PluginSession session = services.scope().session();
			return session.get(SESSION_KEY, CertificadoUiState.class).orElseGet(() -> {
				CertificadoUiState state = new CertificadoUiState();
				try {
					session.put(SESSION_KEY, state);
				} catch (RuntimeException ignored) {
					// sessão encerrada
				}
				return state;
			});
		} catch (RuntimeException e) {
			return new CertificadoUiState();
		}
	}

	public boolean isPainelAberto() {
		return painelAberto;
	}

	public void setPainelAberto(boolean painelAberto) {
		this.painelAberto = painelAberto;
	}

	public void clear() {
		painelAberto = false;
	}
}
