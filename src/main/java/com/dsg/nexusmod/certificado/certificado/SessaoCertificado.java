package com.dsg.nexusmod.certificado.certificado;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.certificado.CertificadoContext;
import com.dsg.nexusmod.certificado.driver.A1Registro;
import com.dsg.nexusmod.certificado.driver.DriverA3;
import com.dsg.nexusmod.certificado.driver.DriverService;
import com.dsg.nexusmod.certificado.settings.CertificadoSettings;

/**
 * Sessão em memória do certificado padrão. Mantém a seleção e a credencial
 * desbloqueada apenas até o descarte do plugin; a credencial nunca é
 * persistida.
 */
public class SessaoCertificado {

	private static final Logger log = LoggerFactory.getLogger(SessaoCertificado.class);

	private final CertificadoSettings settings;
	private final A1Service a1Service;
	private final DriverService driverService;
	private final CertificadoManager manager;
	private final List<Consumer<SelecaoCertificado>> listeners = new CopyOnWriteArrayList<>();

	private SelecaoCertificado selecao;
	private char[] credencial;
	private boolean desbloqueado;

	public SessaoCertificado(CertificadoSettings settings, A1Service a1Service, DriverService driverService,
			CertificadoManager manager) {
		this.settings = settings;
		this.a1Service = a1Service;
		this.driverService = driverService;
		this.manager = manager;
	}

	public String idPadrao() {
		return idPadraoEfetivo();
	}

	public String aliasPadrao() {
		return settings.certificadoPadraoAlias();
	}

	public boolean temPadraoConfigurado() {
		return !idPadraoEfetivo().isBlank();
	}

	private String idPadraoEfetivo() {
		String id = settings.certificadoPadrao();
		if (!id.isBlank()) {
			return id;
		}
		if (settings.certificadoPadraoConfigurado()) {
			return "";
		}
		try {
			for (DriverA3 driver : driverService.todos()) {
				if (driver.padrao()) {
					return "a3:" + driver.id();
				}
			}
		} catch (RuntimeException e) {
			log.debug("Não foi possível resolver o driver PKCS#11 padrão: {}", e.getMessage());
		}
		return "";
	}

	public boolean padraoDisponivel() {
		String id = idPadraoEfetivo();
		if (id.isBlank()) {
			return false;
		}
		try {
			if ("windows-my".equalsIgnoreCase(id)) {
				return CertificadoContext.isWindows() && settings.isUsarWindowsStore();
			}
			if (id.startsWith("a1:")) {
				A1Registro registro = a1Service.buscar(parseId(id, "a1:"));
				if (registro == null) {
					return false;
				}
				Path arquivo = a1Service.resolverArquivo(registro);
				return Files.isRegularFile(arquivo);
			}
			if (id.startsWith("a3:")) {
				return driverService.buscar(parseId(id, "a3:")) != null;
			}
		} catch (RuntimeException e) {
			log.debug("Certificado padrão indisponível: {}", e.getMessage());
		}
		return false;
	}

	public boolean ehPadrao(SelecaoCertificado selecao) {
		if (selecao == null) {
			return false;
		}
		String id = idPadraoEfetivo();
		if (id.isBlank() || !id.equalsIgnoreCase(selecao.idApi())) {
			return false;
		}
		String alias = settings.certificadoPadraoAlias();
		return alias.isBlank() || alias.equals(selecao.alias());
	}

	public synchronized boolean estaDesbloqueado() {
		return desbloqueado;
	}

	public synchronized Optional<SelecaoCertificado> selecaoAtual() {
		return Optional.ofNullable(selecao);
	}

	public synchronized SelecaoCertificado selecaoCompativel(SelecaoCertificado solicitada) {
		if (!desbloqueado || selecao == null || solicitada == null
				|| !selecao.idApi().equalsIgnoreCase(solicitada.idApi())) {
			return null;
		}
		if (solicitada.alias() == null || solicitada.alias().isBlank()) {
			return selecao;
		}
		if (selecao.alias() != null && selecao.alias().equals(solicitada.alias())) {
			return selecao;
		}
		// A credencial é do keystore/token; o alias pode ser outro certificado do mesmo repositório.
		return null;
	}

	public synchronized boolean estaDesbloqueadoPara(SelecaoCertificado selecionada) {
		if (!desbloqueado || selecao == null || selecionada == null) {
			return false;
		}
		if (!selecao.idApi().equalsIgnoreCase(selecionada.idApi())) {
			return false;
		}
		return selecionada.alias() == null || selecionada.alias().isBlank()
				|| Objects.equals(selecao.alias(), selecionada.alias());
	}

	public synchronized char[] credencialParaId(String idApi) {
		if (!desbloqueado || selecao == null || credencial == null || idApi == null
				|| !selecao.idApi().equalsIgnoreCase(idApi)) {
			return null;
		}
		return credencial.clone();
	}

	public char[] credencialPara(SelecaoCertificado selecionada) {
		return selecionada == null ? null : credencialParaId(selecionada.idApi());
	}

	public void desbloquearPadrao(char[] credencialInformada) {
		char[] copia = credencialInformada == null ? null : credencialInformada.clone();
		SelecaoCertificado novaSelecao;
		try {
			novaSelecao = autenticarPadrao(copia);
		} catch (RuntimeException e) {
			CertificadoManager.limpar(copia);
			throw e;
		}
		String idConfigurado = settings.certificadoPadrao();
		String aliasConfigurado = settings.certificadoPadraoAlias();
		synchronized (this) {
			CertificadoManager.limpar(this.credencial);
			this.credencial = copia;
			copia = null;
			this.selecao = novaSelecao;
			this.desbloqueado = true;
		}
		if (idConfigurado.isBlank()
				|| (aliasConfigurado.isBlank() && novaSelecao.alias() != null && !novaSelecao.alias().isBlank())) {
			settings.definirCertificadoPadrao(novaSelecao.idApi(), novaSelecao.alias());
		}
		notificar();
	}

	public void ativarSelecaoAutenticada(SelecaoCertificado selecionada, char[] credencialInformada) {
		if (selecionada == null || selecionada.idApi() == null || selecionada.idApi().isBlank()) {
			throw new CertificadoException("Selecione um certificado para ativar como padrão.");
		}
		if (selecionada.origem() != SelecaoCertificado.Origem.WINDOWS_MY && credencialInformada == null) {
			throw new CertificadoException("Credencial do certificado não informada.");
		}
		settings.definirCertificadoPadrao(selecionada.idApi(), selecionada.alias());
		char[] copia = credencialInformada == null ? null : credencialInformada.clone();
		synchronized (this) {
			limparCredencialLocked();
			this.credencial = copia;
			this.selecao = selecionada;
			this.desbloqueado = true;
		}
		notificar();
	}

	public void definirPadrao(SelecaoCertificado selecionada, char[] credencialInformada) {
		if (selecionada == null || selecionada.idApi() == null || selecionada.idApi().isBlank()) {
			throw new CertificadoException("Selecione um certificado para definir como padrão.");
		}
		boolean jaDesbloqueado = false;
		synchronized (this) {
			if (desbloqueado && selecao != null
					&& selecao.idApi().equalsIgnoreCase(selecionada.idApi())
					&& Objects.equals(normalizar(selecao.alias()), normalizar(selecionada.alias()))) {
				settings.definirCertificadoPadrao(selecionada.idApi(), selecionada.alias());
				jaDesbloqueado = true;
			}
		}
		if (jaDesbloqueado) {
			notificar();
			return;
		}
		String idAnterior = settings.certificadoPadrao();
		String aliasAnterior = settings.certificadoPadraoAlias();
		settings.definirCertificadoPadrao(selecionada.idApi(), selecionada.alias());
		try {
			desbloquearPadrao(credencialInformada);
		} catch (RuntimeException e) {
			if (idAnterior == null || idAnterior.isBlank()) {
				settings.limparCertificadoPadrao();
			} else {
				settings.definirCertificadoPadrao(idAnterior, aliasAnterior);
			}
			throw e;
		}
	}

	public void removerPadrao() {
		settings.limparCertificadoPadrao();
		synchronized (this) {
			limparCredencialLocked();
			selecao = null;
			desbloqueado = false;
		}
		notificar();
	}

	public void removerPadraoSeId(String idApi) {
		if (idApi == null || idApi.isBlank()) {
			return;
		}
		boolean alterado = false;
		synchronized (this) {
			if (settings.certificadoPadrao().equalsIgnoreCase(idApi)) {
				settings.limparCertificadoPadrao();
				alterado = true;
			}
			if (selecao != null && selecao.idApi().equalsIgnoreCase(idApi)) {
				limparCredencialLocked();
				selecao = null;
				desbloqueado = false;
				alterado = true;
			}
		}
		if (alterado) {
			notificar();
		}
	}

	public void limparSessao() {
		boolean alterado;
		synchronized (this) {
			alterado = selecao != null || desbloqueado || credencial != null;
			limparCredencialLocked();
			selecao = null;
			desbloqueado = false;
		}
		if (alterado) {
			notificar();
		}
	}

	public void adicionarListener(Consumer<SelecaoCertificado> listener) {
		if (listener != null) {
			listeners.add(listener);
		}
	}

	public void removerListener(Consumer<SelecaoCertificado> listener) {
		if (listener != null) {
			listeners.remove(listener);
		}
	}

	private SelecaoCertificado autenticarPadrao(char[] credencialInformada) {
		String id = idPadraoEfetivo();
		if (id.isBlank()) {
			throw new CertificadoException("Nenhum certificado padrão definido.");
		}
		String alias = settings.certificadoPadraoAlias();
		if ("windows-my".equalsIgnoreCase(id)) {
			List<CertificadoListado> lista = manager.listarWindowsMy();
			CertificadoListado escolhido = escolherCertificado(lista, alias, id);
			return SelecaoCertificado.windowsMy(escolhido.alias(), escolhido.info());
		}
		if (id.startsWith("a1:")) {
			if (credencialInformada == null) {
				throw new CertificadoException("Informe a senha do certificado A1 padrão.");
			}
			A1Registro registro = a1Service.buscar(parseId(id, "a1:"));
			if (registro == null) {
				throw new CertificadoException("Certificado A1 padrão não encontrado: " + id);
			}
			char[] credencialListagem = credencialInformada.clone();
			try {
				List<CertificadoListado> lista = manager.listarA1(registro, credencialListagem);
				CertificadoListado escolhido = escolherCertificado(lista, alias, id);
				return SelecaoCertificado.a1(registro, escolhido.alias(), escolhido.info());
			} finally {
				CertificadoManager.limpar(credencialListagem);
			}
		}
		if (id.startsWith("a3:")) {
			if (credencialInformada == null) {
				throw new CertificadoException("Informe o PIN do token A3 padrão.");
			}
			DriverA3 driver = driverService.buscar(parseId(id, "a3:"));
			if (driver == null) {
				throw new CertificadoException("Driver PKCS#11 padrão não encontrado: " + id);
			}
			char[] pinListagem = credencialInformada.clone();
			try {
				List<CertificadoListado> lista = manager.listarA3(driver, pinListagem);
				CertificadoListado escolhido = escolherCertificado(lista, alias, id);
				return SelecaoCertificado.pkcs11(driver, escolhido.alias(), escolhido.info());
			} finally {
				CertificadoManager.limpar(pinListagem);
			}
		}
		throw new CertificadoException("Identificador de certificado padrão inválido: " + id);
	}

	private static CertificadoListado escolherCertificado(List<CertificadoListado> lista, String alias, String id) {
		if (lista == null || lista.isEmpty()) {
			throw new CertificadoException("Nenhum certificado com chave privada disponível no certificado padrão "
					+ id + ".");
		}
		if (alias != null && !alias.isBlank()) {
			for (CertificadoListado item : lista) {
				if (alias.equals(item.alias())) {
					return item;
				}
			}
			throw new CertificadoException("O certificado padrão \"" + alias
					+ "\" não foi encontrado no dispositivo.");
		}
		return lista.get(0);
	}

	private static long parseId(String id, String prefixo) {
		try {
			return Long.parseLong(id.substring(prefixo.length()));
		} catch (NumberFormatException e) {
			throw new CertificadoException("Identificador de certificado padrão inválido: " + id);
		}
	}

	private static String normalizar(String valor) {
		return valor == null || valor.isBlank() ? null : valor;
	}

	private void limparCredencialLocked() {
		CertificadoManager.limpar(credencial);
		credencial = null;
	}

	private void notificar() {
		SelecaoCertificado atual;
		synchronized (this) {
			atual = desbloqueado && selecao != null ? selecao : null;
		}
		for (Consumer<SelecaoCertificado> listener : listeners) {
			try {
				listener.accept(atual);
			} catch (RuntimeException e) {
				log.warn("Falha ao notificar mudança da sessão de certificado: {}", e.getMessage());
			}
		}
	}
}
