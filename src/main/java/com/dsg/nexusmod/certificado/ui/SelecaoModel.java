package com.dsg.nexusmod.certificado.ui;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import com.dsg.nexusmod.certificado.certificado.SelecaoCertificado;

/**
 * Estado compartilhado da seleção de certificado entre as abas da tela.
 */
final class SelecaoModel {

	private final List<Consumer<SelecaoCertificado>> listeners = new CopyOnWriteArrayList<>();
	private volatile SelecaoCertificado atual;

	SelecaoCertificado get() {
		return atual;
	}

	void set(SelecaoCertificado selecao) {
		this.atual = selecao;
		for (Consumer<SelecaoCertificado> listener : listeners) {
			listener.accept(selecao);
		}
	}

	void addListener(Consumer<SelecaoCertificado> listener) {
		if (listener != null) {
			listeners.add(listener);
		}
	}
}
