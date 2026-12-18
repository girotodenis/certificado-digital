package com.dsg.nexusmod.certificado.settings;

import java.util.List;
import java.util.Map;

import com.dsg.nexusmod.ui.SettingsField;
import com.dsg.nexusmod.ui.SettingsService;

/**
 * Namespace, chaves e leitura tipada das configurações do plugin.
 */
public final class CertificadoSettings {

	public static final String NAMESPACE = "certificado-digital";

	public static final String KEY_DESCOBERTA_AUTOMATICA = "a3.descobertaAutomatica";
	public static final String KEY_USAR_WINDOWS_STORE = "a3.usarWindowsStore";
	public static final String KEY_LIBRARY_PADRAO = "pkcs11.libraryPadrao";
	public static final String KEY_SLOT_LIST_INDEX = "pkcs11.slotListIndex";
	public static final String KEY_SLOT = "pkcs11.slot";
	public static final String KEY_ALGORITMO = "assinatura.algoritmo";
	public static final String KEY_INCLUIR_CADEIA = "assinatura.incluirCadeia";
	public static final String KEY_BLOQUEAR_VENCIDO = "assinatura.bloquearCertificadoVencido";
	public static final String KEY_GERAR_ANEXADA = "assinatura.gerarAnexada";
	public static final String KEY_GERAR_DESTACADA = "assinatura.gerarDestacada";
	public static final String KEY_JSON_BASE64 = "json.incluirAssinaturaBase64";
	public static final String KEY_TRUSTSTORE = "validacao.truststore";
	public static final String KEY_CERTIFICADO_PADRAO = "certificado.padrao";
	public static final String KEY_CERTIFICADO_PADRAO_ALIAS = "certificado.padrao.alias";

	public static final String KEY_SERVICO_HABILITADO = "servico.habilitado";
	public static final String KEY_SERVICO_HOST = "servico.host";
	public static final String KEY_SERVICO_PORTA = "servico.porta";
	public static final String KEY_SERVICO_HTTPS = "servico.https";
	public static final String KEY_SERVICO_ORIGENS = "servico.origens";
	public static final String KEY_SERVICO_TOKEN = "servico.token";
	public static final String KEY_SERVICO_CREDENCIAL_REQUISICAO = "servico.credencial.requisicao";
	public static final String KEY_SERVICO_MAX_UPLOAD_MB = "servico.maxUploadMb";
	public static final String KEY_SERVICO_TIMEOUT_SEGUNDOS = "servico.timeoutSegundos";
	public static final String KEY_SERVICO_CERTIFICADO = "servico.certificado";
	public static final String KEY_SERVICO_CERTIFICADO_ALIAS = "servico.certificado.alias";

	public static final String SERVICO_HOST_PADRAO = "127.0.0.1";
	public static final String SERVICO_PORTA_PADRAO = "4568";
	public static final String SERVICO_MAX_UPLOAD_MB_PADRAO = "50";
	public static final String SERVICO_TIMEOUT_SEGUNDOS_PADRAO = "120";

	public static final String ALGORITMO_PADRAO = "SHA256withRSA";
	public static final String SLOT_LIST_INDEX_PADRAO = "0";

	private final SettingsService service;

	public CertificadoSettings(SettingsService service) {
		this.service = service;
	}

	private String get(String key, String defaultValue) {
		if (service == null) {
			return defaultValue;
		}
		String value = service.get(NAMESPACE, key, defaultValue);
		return value == null ? defaultValue : value;
	}

	private boolean getBoolean(String key, boolean defaultValue) {
		return "true".equalsIgnoreCase(get(key, String.valueOf(defaultValue)).trim());
	}

	public boolean isDescobertaAutomatica() {
		return getBoolean(KEY_DESCOBERTA_AUTOMATICA, true);
	}

	public boolean isUsarWindowsStore() {
		return getBoolean(KEY_USAR_WINDOWS_STORE, true);
	}

	public String libraryPadrao() {
		return get(KEY_LIBRARY_PADRAO, "").trim();
	}

	public String slotListIndex() {
		String value = get(KEY_SLOT_LIST_INDEX, SLOT_LIST_INDEX_PADRAO).trim();
		return value.isEmpty() ? SLOT_LIST_INDEX_PADRAO : value;
	}

	public String slot() {
		return get(KEY_SLOT, "").trim();
	}

	public String algoritmo() {
		String value = get(KEY_ALGORITMO, ALGORITMO_PADRAO).trim();
		return value.isEmpty() ? ALGORITMO_PADRAO : value;
	}

	public boolean incluirCadeia() {
		return getBoolean(KEY_INCLUIR_CADEIA, true);
	}

	public boolean bloquearCertificadoVencido() {
		return getBoolean(KEY_BLOQUEAR_VENCIDO, true);
	}

	public boolean gerarAnexada() {
		return getBoolean(KEY_GERAR_ANEXADA, true);
	}

	public boolean gerarDestacada() {
		return getBoolean(KEY_GERAR_DESTACADA, true);
	}

	public boolean jsonIncluirAssinaturaBase64() {
		return getBoolean(KEY_JSON_BASE64, true);
	}

	public String truststore() {
		return get(KEY_TRUSTSTORE, "").trim();
	}

	public String certificadoPadrao() {
		return get(KEY_CERTIFICADO_PADRAO, "").trim();
	}

	public String certificadoPadraoAlias() {
		return get(KEY_CERTIFICADO_PADRAO_ALIAS, "").trim();
	}

	public boolean certificadoPadraoConfigurado() {
		if (service == null) {
			return false;
		}
		Map<String, String> valores = service.getAll(NAMESPACE);
		return valores != null && valores.containsKey(KEY_CERTIFICADO_PADRAO);
	}

	public void definirCertificadoPadrao(String id, String alias) {
		if (service == null) {
			return;
		}
		service.set(NAMESPACE, KEY_CERTIFICADO_PADRAO, id == null ? "" : id.trim());
		service.set(NAMESPACE, KEY_CERTIFICADO_PADRAO_ALIAS, alias == null ? "" : alias.trim());
	}

	public void limparCertificadoPadrao() {
		definirCertificadoPadrao("", "");
	}

	public boolean isServicoHabilitado() {
		return getBoolean(KEY_SERVICO_HABILITADO, false);
	}

	public String servicoHost() {
		String value = get(KEY_SERVICO_HOST, SERVICO_HOST_PADRAO).trim();
		return value.isEmpty() ? SERVICO_HOST_PADRAO : value;
	}

	public String servicoPorta() {
		String value = get(KEY_SERVICO_PORTA, SERVICO_PORTA_PADRAO).trim();
		return value.isEmpty() ? SERVICO_PORTA_PADRAO : value;
	}

	public boolean isServicoHttps() {
		return getBoolean(KEY_SERVICO_HTTPS, true);
	}

	public String servicoOrigens() {
		return get(KEY_SERVICO_ORIGENS, "").trim();
	}

	public String servicoToken() {
		return get(KEY_SERVICO_TOKEN, "").trim();
	}

	public boolean isServicoCredencialRequisicao() {
		return getBoolean(KEY_SERVICO_CREDENCIAL_REQUISICAO, false);
	}

	public String servicoMaxUploadMb() {
		String value = get(KEY_SERVICO_MAX_UPLOAD_MB, SERVICO_MAX_UPLOAD_MB_PADRAO).trim();
		return value.isEmpty() ? SERVICO_MAX_UPLOAD_MB_PADRAO : value;
	}

	public String servicoTimeoutSegundos() {
		String value = get(KEY_SERVICO_TIMEOUT_SEGUNDOS, SERVICO_TIMEOUT_SEGUNDOS_PADRAO).trim();
		return value.isEmpty() ? SERVICO_TIMEOUT_SEGUNDOS_PADRAO : value;
	}

	public String servicoCertificado() {
		return get(KEY_SERVICO_CERTIFICADO, "").trim();
	}

	public String servicoCertificadoAlias() {
		return get(KEY_SERVICO_CERTIFICADO_ALIAS, "").trim();
	}

	public void definirServicoHabilitado(boolean habilitado) {
		gravar(KEY_SERVICO_HABILITADO, String.valueOf(habilitado));
	}

	public void definirServicoHost(String host) {
		gravar(KEY_SERVICO_HOST, host == null ? SERVICO_HOST_PADRAO : host.trim());
	}

	public void definirServicoPorta(String porta) {
		gravar(KEY_SERVICO_PORTA, porta == null ? SERVICO_PORTA_PADRAO : porta.trim());
	}

	public void definirServicoHttps(boolean https) {
		gravar(KEY_SERVICO_HTTPS, String.valueOf(https));
	}

	public void definirServicoToken(String token) {
		gravar(KEY_SERVICO_TOKEN, token == null ? "" : token.trim());
	}

	public void definirServicoOrigens(String origens) {
		gravar(KEY_SERVICO_ORIGENS, origens == null ? "" : origens.trim());
	}

	public void definirServicoCredencialRequisicao(boolean permitir) {
		gravar(KEY_SERVICO_CREDENCIAL_REQUISICAO, String.valueOf(permitir));
	}

	public void definirServicoMaxUploadMb(String mb) {
		gravar(KEY_SERVICO_MAX_UPLOAD_MB, mb == null ? SERVICO_MAX_UPLOAD_MB_PADRAO : mb.trim());
	}

	public void definirServicoTimeoutSegundos(String segundos) {
		gravar(KEY_SERVICO_TIMEOUT_SEGUNDOS, segundos == null ? SERVICO_TIMEOUT_SEGUNDOS_PADRAO : segundos.trim());
	}

	public void definirServicoCertificado(String id, String alias) {
		gravar(KEY_SERVICO_CERTIFICADO, id == null ? "" : id.trim());
		gravar(KEY_SERVICO_CERTIFICADO_ALIAS, alias == null ? "" : alias.trim());
	}

	private void gravar(String key, String value) {
		if (service != null) {
			service.set(NAMESPACE, key, value);
		}
	}

	public static List<SettingsField> fields() {
		return List.of(
				SettingsField.bool(KEY_DESCOBERTA_AUTOMATICA,
						"Detectar bibliotecas PKCS#11 conhecidas automaticamente", true),
				SettingsField.bool(KEY_USAR_WINDOWS_STORE,
						"No Windows, usar o repositório Windows-MY (SunMSCAPI)", true),
				SettingsField.text(KEY_LIBRARY_PADRAO,
						"Caminho de biblioteca PKCS#11 preferido (vazio = driver padrão do banco)", ""),
				SettingsField.text(KEY_SLOT_LIST_INDEX,
						"Índice do slot PKCS#11 (padrão 0)", SLOT_LIST_INDEX_PADRAO),
				SettingsField.text(KEY_SLOT,
						"ID explícito de slot PKCS#11 (quando preenchido, prevalece sobre o índice)", ""),
				SettingsField.text(KEY_ALGORITMO,
						"Algoritmo de assinatura CMS", ALGORITMO_PADRAO),
				SettingsField.bool(KEY_INCLUIR_CADEIA,
						"Incluir a cadeia completa do certificado no CMS", true),
				SettingsField.bool(KEY_BLOQUEAR_VENCIDO,
						"Impedir assinatura com certificado fora da validade", true),
				SettingsField.bool(KEY_GERAR_ANEXADA,
						"Gerar assinatura anexada (.p7m) por padrão", true),
				SettingsField.bool(KEY_GERAR_DESTACADA,
						"Gerar assinatura destacada (.p7s) por padrão", true),
				SettingsField.bool(KEY_JSON_BASE64,
						"Incluir a assinatura em base64 no JSON", true),
				SettingsField.text(KEY_TRUSTSTORE,
						"Truststore opcional para validar a cadeia de confiança", ""),
				SettingsField.text(KEY_CERTIFICADO_PADRAO,
						"Certificado padrão (a1:<id>, a3:<id> ou windows-my; vazio = nenhum)", ""),
				SettingsField.text(KEY_CERTIFICADO_PADRAO_ALIAS,
						"Alias do certificado padrão (opcional quando houver apenas um)", ""),
				SettingsField.bool(KEY_SERVICO_HABILITADO,
						"Serviço REST: iniciar automaticamente com o plugin", false),
				SettingsField.text(KEY_SERVICO_HOST,
						"Serviço REST: endereço de bind (padrão 127.0.0.1)", SERVICO_HOST_PADRAO),
				SettingsField.text(KEY_SERVICO_PORTA,
						"Serviço REST: porta HTTPS", SERVICO_PORTA_PADRAO),
				SettingsField.bool(KEY_SERVICO_HTTPS,
						"Serviço REST: exigir HTTPS (obrigatório fora do loopback)", true),
				SettingsField.text(KEY_SERVICO_ORIGENS,
						"Serviço REST: origens CORS permitidas (separadas por vírgula)", ""),
				SettingsField.text(KEY_SERVICO_TOKEN,
						"Serviço REST: token de API (X-API-Key; vazio = sem token)", ""),
				SettingsField.bool(KEY_SERVICO_CREDENCIAL_REQUISICAO,
						"Serviço REST: aceitar senha/PIN no header da requisição HTTPS", false),
				SettingsField.text(KEY_SERVICO_MAX_UPLOAD_MB,
						"Serviço REST: tamanho máximo de requisição (MB)", SERVICO_MAX_UPLOAD_MB_PADRAO),
				SettingsField.text(KEY_SERVICO_TIMEOUT_SEGUNDOS,
						"Serviço REST: timeout de operação (segundos)", SERVICO_TIMEOUT_SEGUNDOS_PADRAO),
				SettingsField.text(KEY_SERVICO_CERTIFICADO,
						"Serviço REST: certificado fixo (vazio = padrão/sessão)", ""),
				SettingsField.text(KEY_SERVICO_CERTIFICADO_ALIAS,
						"Serviço REST: alias do certificado fixo", ""));
	}
}
