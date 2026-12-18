package com.dsg.nexusmod.certificado.certificado;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Estado compartilhado da seleção de certificado entre as abas e telas.
 */
public final class SelecaoModel {

	private final List<Consumer<SelecaoCertificado>> listeners = new CopyOnWriteArrayList<>();
	private volatile SelecaoCertificado atual;

	public SelecaoCertificado get() {
		return atual;
	}

	public void set(SelecaoCertificado selecao) {
		this.atual = selecao;
		for (Consumer<SelecaoCertificado> listener : listeners) {
			listener.accept(selecao);
		}
	}

	public void addListener(Consumer<SelecaoCertificado> listener) {
		if (listener != null) {
			listeners.add(listener);
		}
	}

	public void removeListener(Consumer<SelecaoCertificado> listener) {
		if (listener != null) {
			listeners.remove(listener);
		}
	}
}
