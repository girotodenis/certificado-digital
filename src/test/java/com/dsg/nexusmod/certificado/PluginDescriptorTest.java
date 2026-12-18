package com.dsg.nexusmod.certificado;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.pf4j.Plugin;

import com.dsg.nexusmod.certificado.extension.CertificadoScreenProvider;
import com.dsg.nexusmod.certificado.extension.CertificadoFooterActionProvider;
import com.dsg.nexusmod.certificado.extension.CertificadoPainelProvider;
import com.dsg.nexusmod.certificado.extension.CertificadoSettingsContributor;
import com.dsg.nexusmod.ui.FooterActionProvider;
import com.dsg.nexusmod.ui.ScreenProvider;
import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SidePanelProvider;

class PluginDescriptorTest {

	@Test
	void descritorDeveEstarValido() throws Exception {
		Properties props = new Properties();
		try (InputStream in = getClass().getResourceAsStream("/plugin.properties")) {
			assertNotNull(in);
			props.load(in);
		}
		assertEquals("certificado-digital", props.getProperty("plugin.id"));
		assertEquals("Certificado Digital", props.getProperty("plugin.name"));
		assertEquals("1.3.0", props.getProperty("plugin.version"));
		assertEquals("com.dsg.nexusmod.certificado.CertificadoActivator", props.getProperty("plugin.class"));
		Class<?> activator = Class.forName(props.getProperty("plugin.class"));
		assertTrue(Plugin.class.isAssignableFrom(activator));
		assertTrue(ScreenProvider.class.isAssignableFrom(CertificadoScreenProvider.class));
		assertTrue(SettingsContributor.class.isAssignableFrom(CertificadoSettingsContributor.class));
		assertTrue(SidePanelProvider.class.isAssignableFrom(CertificadoPainelProvider.class));
		assertTrue(FooterActionProvider.class.isAssignableFrom(CertificadoFooterActionProvider.class));
	}

	@Test
	void extensionProcessorDeveGerarIndiceDeExtensoes() throws Exception {
		java.nio.file.Path idxPath = java.nio.file.Path.of("target/classes/META-INF/extensions.idx");
		assertTrue(java.nio.file.Files.isRegularFile(idxPath), "extensions.idx não gerado");
		String idx = java.nio.file.Files.readString(idxPath, StandardCharsets.UTF_8);
		assertTrue(idx.contains(CertificadoScreenProvider.class.getName()));
		assertTrue(idx.contains(CertificadoSettingsContributor.class.getName()));
		assertTrue(idx.contains(CertificadoPainelProvider.class.getName()));
		assertTrue(idx.contains(CertificadoFooterActionProvider.class.getName()));
	}
}
