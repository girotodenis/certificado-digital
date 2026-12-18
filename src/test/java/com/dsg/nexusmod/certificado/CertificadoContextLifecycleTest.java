package com.dsg.nexusmod.certificado;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.certificado.support.TestPluginServices;
import com.dsg.nexusmod.certificado.ui.CertificadoFlutuanteController;

class CertificadoContextLifecycleTest {

	@TempDir
	Path tempDir;

	@Test
	void descarteDoPainelNaoLiberaContextoEUnloadLibera() {
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoContext context = CertificadoContext.obterOuCriar(services);
			assertNotNull(context);
			assertFalse(context.isClosed());

			CertificadoFlutuanteController controller = new CertificadoFlutuanteController(context);
			controller.onInit(null);
			controller.onChange(null);
			controller.onHide();
			controller.onDispose();

			assertFalse(context.isClosed());
			assertSame(context, CertificadoContext.obterOuCriar(services));

			CertificadoContext.liberar(services, context);
			assertTrue(context.isClosed());
			assertNull(services.scope().session().get(CertificadoContext.SESSION_KEY));
		}
	}
}
