package com.dsg.nexusmod.certificado.servico;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.certificado.settings.CertificadoSettings;
import com.dsg.nexusmod.certificado.support.InMemorySettingsService;

class ServicoRestConfigTest {

	@Test
	void deveUsarDefaults() {
		InMemorySettingsService service = new InMemorySettingsService();
		ServicoRestConfig config = ServicoRestConfig.from(new CertificadoSettings(service));
		assertEquals("127.0.0.1", config.host());
		assertEquals(4568, config.porta());
		assertTrue(config.https());
		assertTrue(config.origens().isEmpty());
		assertEquals("", config.token());
		assertFalse(config.tokenObrigatorio());
		assertFalse(config.credencialRequisicao());
		assertEquals(50L * 1024 * 1024, config.maxUploadBytes());
		assertEquals(120, config.timeoutSegundos());
		assertEquals("https://127.0.0.1:4568", config.url(0));
	}

	@Test
	void deveLerValoresEParsearOrigens() {
		InMemorySettingsService service = new InMemorySettingsService();
		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_SERVICO_HOST, "localhost");
		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_SERVICO_PORTA, "9443");
		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_SERVICO_HTTPS, "false");
		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_SERVICO_ORIGENS,
				"https://a.example.com, https://b.example.com ,");
		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_SERVICO_TOKEN, " token ");
		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_SERVICO_MAX_UPLOAD_MB, "10");
		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_SERVICO_TIMEOUT_SEGUNDOS, "30");
		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_SERVICO_CREDENCIAL_REQUISICAO, "true");
		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_SERVICO_CERTIFICADO, "a1:3");
		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_SERVICO_CERTIFICADO_ALIAS, "titular");

		ServicoRestConfig config = ServicoRestConfig.from(new CertificadoSettings(service));
		assertEquals("localhost", config.host());
		assertEquals(9443, config.porta());
		assertFalse(config.https());
		assertEquals(List.of("https://a.example.com", "https://b.example.com"), config.origens());
		assertEquals("token", config.token());
		assertTrue(config.tokenObrigatorio());
		assertTrue(config.credencialRequisicao());
		assertEquals(10L * 1024 * 1024, config.maxUploadBytes());
		assertEquals(30, config.timeoutSegundos());
		assertEquals("a1:3", config.certificadoId());
		assertEquals("titular", config.certificadoAlias());
		assertEquals("http://localhost:9443", config.url(0));
	}

	@Test
	void deveValidarConfiguracao() {
		InMemorySettingsService service = new InMemorySettingsService();
		CertificadoSettings settings = new CertificadoSettings(service);
		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_SERVICO_PORTA, "sessenta");
		ServicoRestException erro = assertThrows(ServicoRestException.class,
				() -> ServicoRestConfig.from(settings));
		assertEquals(400, erro.status());
		assertEquals("CONFIG_INVALIDA", erro.codigo());

		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_SERVICO_PORTA, "70000");
		assertThrows(ServicoRestException.class, () -> ServicoRestConfig.from(settings));

		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_SERVICO_PORTA, "8443");
		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_SERVICO_HOST, "0.0.0.0");
		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_SERVICO_HTTPS, "false");
		assertThrows(ServicoRestException.class, () -> ServicoRestConfig.from(settings));

		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_SERVICO_HOST, "127.0.0.1");
		assertFalse(ServicoRestConfig.from(settings).https());

		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_SERVICO_HTTPS, "true");
		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_SERVICO_MAX_UPLOAD_MB, "0");
		assertThrows(ServicoRestException.class, () -> ServicoRestConfig.from(settings));

		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_SERVICO_MAX_UPLOAD_MB, "50");
		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_SERVICO_TIMEOUT_SEGUNDOS, "99999");
		assertThrows(ServicoRestException.class, () -> ServicoRestConfig.from(settings));
	}

	@Test
	void deveReconhecerLoopback() {
		assertTrue(ServicoRestConfig.isLoopback("127.0.0.1"));
		assertTrue(ServicoRestConfig.isLoopback("localhost"));
		assertTrue(ServicoRestConfig.isLoopback("::1"));
		assertFalse(ServicoRestConfig.isLoopback("0.0.0.0"));
		assertFalse(ServicoRestConfig.isLoopback("192.168.0.10"));
	}
}
