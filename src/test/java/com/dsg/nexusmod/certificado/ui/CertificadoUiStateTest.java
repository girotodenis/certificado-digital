package com.dsg.nexusmod.certificado.ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.certificado.support.TestPluginServices;

class CertificadoUiStateTest {

	@TempDir
	Path tempDir;

	@Test
	void deveArmazenarEstadoNaSessaoDoPlugin() {
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoUiState state = CertificadoUiState.from(services);
			assertNotNull(state);
			assertFalse(state.isPainelAberto());

			state.setPainelAberto(true);
			assertSame(state, CertificadoUiState.from(services));
			assertTrue(CertificadoUiState.from(services).isPainelAberto());
			assertTrue(services.scope().session()
					.get(CertificadoUiState.SESSION_KEY, CertificadoUiState.class).isPresent());

			state.clear();
			assertFalse(CertificadoUiState.from(services).isPainelAberto());
		}
	}

	@Test
	void deveFuncionarSemSessaoDisponivel() {
		CertificadoUiState state = CertificadoUiState.from(null);
		state.setPainelAberto(true);
		assertTrue(state.isPainelAberto());
	}
}
