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
		assertEquals(14, fields.size());
		assertEquals(CertificadoSettings.KEY_TRUSTSTORE, fields.get(11).key());
		assertEquals(CertificadoSettings.KEY_CERTIFICADO_PADRAO, fields.get(12).key());
		assertEquals(CertificadoSettings.KEY_CERTIFICADO_PADRAO_ALIAS, fields.get(13).key());
		assertEquals(SettingsField.Type.BOOLEAN, fields.get(0).type());
		assertEquals("true", fields.get(0).defaultValue());
		CertificadoSettingsContributor contributor = new CertificadoSettingsContributor();
		assertEquals(CertificadoSettings.NAMESPACE, contributor.id());
		assertEquals("Certificado Digital", contributor.title());
		assertEquals(14, contributor.fields().size());
	}
}
