package com.dsg.nexusmod.certificado.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.certificado.extension.CertificadoSettingsContributor;
import com.dsg.nexusmod.certificado.support.InMemorySettingsService;
import com.dsg.nexusmod.ui.SettingsField;

class CertificadoSettingsTest {

	@Test
	void deveLerDefaultsETipagem() {
		InMemorySettingsService service = new InMemorySettingsService();
		CertificadoSettings settings = new CertificadoSettings(service);

		assertTrue(settings.isDescobertaAutomatica());
		assertTrue(settings.isUsarWindowsStore());
		assertEquals("", settings.libraryPadrao());
		assertEquals("0", settings.slotListIndex());
		assertEquals("", settings.slot());
		assertEquals("SHA256withRSA", settings.algoritmo());
		assertTrue(settings.incluirCadeia());
		assertTrue(settings.bloquearCertificadoVencido());
		assertTrue(settings.gerarAnexada());
		assertTrue(settings.gerarDestacada());
		assertTrue(settings.jsonIncluirAssinaturaBase64());
		assertEquals("", settings.truststore());
		assertEquals("", settings.certificadoPadrao());
		assertEquals("", settings.certificadoPadraoAlias());
		assertFalse(settings.isServicoHabilitado());
		assertEquals("127.0.0.1", settings.servicoHost());
		assertEquals("4568", settings.servicoPorta());
		assertTrue(settings.isServicoHttps());
		assertEquals("", settings.servicoOrigens());
		assertEquals("", settings.servicoToken());
		assertFalse(settings.isServicoCredencialRequisicao());
		assertEquals("50", settings.servicoMaxUploadMb());
		assertEquals("120", settings.servicoTimeoutSegundos());
		assertEquals("", settings.servicoCertificado());
		assertEquals("", settings.servicoCertificadoAlias());
		settings.definirServicoPorta("9443");
		settings.definirServicoHost("localhost");
		settings.definirServicoHttps(false);
		settings.definirServicoToken("abc");
		settings.definirServicoOrigens("https://a.test");
		settings.definirServicoMaxUploadMb("10");
		settings.definirServicoTimeoutSegundos("30");
		settings.definirServicoCredencialRequisicao(true);
		settings.definirServicoHabilitado(true);
		settings.definirServicoCertificado("a1:3", "alias");
		assertEquals("9443", settings.servicoPorta());
		assertEquals("localhost", settings.servicoHost());
		assertFalse(settings.isServicoHttps());
		assertEquals("abc", settings.servicoToken());
		assertEquals("https://a.test", settings.servicoOrigens());
		assertEquals("10", settings.servicoMaxUploadMb());
		assertEquals("30", settings.servicoTimeoutSegundos());
		assertTrue(settings.isServicoCredencialRequisicao());
		assertTrue(settings.isServicoHabilitado());
		assertEquals("a1:3", settings.servicoCertificado());
		assertEquals("alias", settings.servicoCertificadoAlias());
		settings.definirServicoPorta("4568");
		settings.definirServicoHost("127.0.0.1");
		settings.definirServicoHttps(true);

		settings.definirCertificadoPadrao("a1:3", "titular");
		assertEquals("a1:3", settings.certificadoPadrao());
		assertEquals("titular", settings.certificadoPadraoAlias());
		settings.limparCertificadoPadrao();
		assertEquals("", settings.certificadoPadrao());
		assertEquals("", settings.certificadoPadraoAlias());

		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_DESCOBERTA_AUTOMATICA, "false");
		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_ALGORITMO, "SHA512withRSA");
		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_SLOT, "3");
		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_SLOT_LIST_INDEX, "");
		service.set(CertificadoSettings.NAMESPACE, CertificadoSettings.KEY_INCLUIR_CADEIA, "false");
		assertFalse(settings.isDescobertaAutomatica());
		assertEquals("SHA512withRSA", settings.algoritmo());
		assertEquals("3", settings.slot());
		assertEquals("0", settings.slotListIndex());
		assertFalse(settings.incluirCadeia());
	}

	@Test
	void contribuirComTodosOsCampos() {
		List<SettingsField> fields = CertificadoSettings.fields();
		assertEquals(25, fields.size());
		assertEquals(CertificadoSettings.KEY_TRUSTSTORE, fields.get(11).key());
		assertEquals(CertificadoSettings.KEY_CERTIFICADO_PADRAO, fields.get(12).key());
		assertEquals(CertificadoSettings.KEY_CERTIFICADO_PADRAO_ALIAS, fields.get(13).key());
		assertEquals(CertificadoSettings.KEY_SERVICO_HABILITADO, fields.get(14).key());
		assertEquals(CertificadoSettings.KEY_SERVICO_HOST, fields.get(15).key());
		assertEquals(CertificadoSettings.KEY_SERVICO_PORTA, fields.get(16).key());
		assertEquals(CertificadoSettings.KEY_SERVICO_HTTPS, fields.get(17).key());
		assertEquals(CertificadoSettings.KEY_SERVICO_TOKEN, fields.get(19).key());
		assertEquals(SettingsField.Type.BOOLEAN, fields.get(0).type());
		assertEquals("true", fields.get(0).defaultValue());
		CertificadoSettingsContributor contributor = new CertificadoSettingsContributor();
		assertEquals(CertificadoSettings.NAMESPACE, contributor.id());
		assertEquals("Certificado Digital", contributor.title());
		assertEquals(25, contributor.fields().size());
	}
}
