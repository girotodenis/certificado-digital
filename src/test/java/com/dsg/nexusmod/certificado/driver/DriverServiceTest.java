package com.dsg.nexusmod.certificado.driver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.certificado.CertificadoContext;
import com.dsg.nexusmod.certificado.certificado.CertificadoException;
import com.dsg.nexusmod.certificado.settings.CertificadoSettings;
import com.dsg.nexusmod.certificado.support.TestPluginServices;

class DriverServiceTest {

	@TempDir
	Path tempDir;

	@Test
	void deveCadastrarDefinirPadraoEremoverDrivers() throws Exception {
		Path lib1 = criarBiblioteca("lib1.so");
		Path lib2 = criarBiblioteca("lib2.so");
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoContext context = CertificadoContext.criar(services);
			try {
				DriverService driverService = context.driverService();
				DriverA3 primeiro = driverService.adicionar("Driver 1", lib1.toString());
				DriverA3 segundo = driverService.adicionar("Driver 2", lib2.toString());

				assertTrue(primeiro.padrao());
				assertFalse(segundo.padrao());
				assertEquals(primeiro.id(), driverService.driverPadrao().id());

				driverService.definirPadrao(segundo);
				List<DriverA3> lista = driverService.todos();
				assertEquals(segundo.id(), driverService.driverPadrao().id());
				assertEquals(1, lista.stream().filter(DriverA3::padrao).count());

				services.settingsConcrete().set(CertificadoSettings.NAMESPACE,
						CertificadoSettings.KEY_LIBRARY_PADRAO, lib1.toString());
				assertEquals(primeiro.id(), driverService.driverPadrao().id());
				services.settingsConcrete().set(CertificadoSettings.NAMESPACE,
						CertificadoSettings.KEY_LIBRARY_PADRAO, "");

				driverService.remover(primeiro);
				assertEquals(1, driverService.todos().size());
				assertTrue(driverService.todos().get(0).padrao());
				assertThrows(CertificadoException.class, () -> driverService.remover(driverService.todos().get(0)));
			} finally {
				context.close();
			}
		}
	}

	@Test
	void deveGerarConfiguracaoPkcs11NodiretorioDoPlugin() throws Exception {
		Path lib = criarBiblioteca("libcfg.so");
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoContext context = CertificadoContext.criar(services);
			try {
				DriverA3 driver = context.driverService().adicionar("Driver Config", lib.toString());
				CertificadoSettings settings = context.settings();
				services.settingsConcrete().set(CertificadoSettings.NAMESPACE,
						CertificadoSettings.KEY_SLOT_LIST_INDEX, "2");
				services.settingsConcrete().set(CertificadoSettings.NAMESPACE,
						CertificadoSettings.KEY_SLOT, "");
				Pkcs11ConfigWriter.Configuracao config =
						context.driverService().prepararConfiguracao(driver);
				assertTrue(config.arquivo().normalize().startsWith(context.getPkcs11Dir().normalize()));
				assertTrue(config.arquivo().getFileName().toString().startsWith("pkcs11-"));
				String conteudo = Files.readString(config.arquivo());
				assertTrue(conteudo.contains("name = CertificadoDigital_" + driver.id()));
				assertTrue(conteudo.contains("library = " + lib.toAbsolutePath().normalize()));
				assertTrue(conteudo.contains("slotListIndex = 2"));
				assertFalse(conteudo.contains("\nslot = "));

				services.settingsConcrete().set(CertificadoSettings.NAMESPACE,
						CertificadoSettings.KEY_SLOT, "7");
				Pkcs11ConfigWriter.Configuracao comSlot =
						context.driverService().prepararConfiguracao(driver);
				String conteudoSlot = Files.readString(comSlot.arquivo());
				assertTrue(conteudoSlot.contains("slot = 7"));
				assertFalse(conteudoSlot.contains("slotListIndex"));

				services.settingsConcrete().set(CertificadoSettings.NAMESPACE,
						CertificadoSettings.KEY_SLOT, "abc");
				assertThrows(CertificadoException.class,
						() -> context.driverService().prepararConfiguracao(driver));

				context.pkcs11ConfigWriter().remover(driver);
				assertFalse(Files.exists(config.arquivo()));
				assertNotNull(settings);
			} finally {
				context.close();
			}
		}
	}

	@Test
	void deveImportarConfiguracaoLegadaUmaUnicaVez() throws Exception {
		Path lib = criarBiblioteca("legado.so");
		Path configDir = tempDir.resolve("config");
		Files.createDirectories(configDir);
		Files.writeString(configDir.resolve("drivers_carregados.properties"),
				"TokenLegado=" + lib.toAbsolutePath().normalize() + " *\n");
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoContext context = CertificadoContext.criar(services);
			try {
				List<DriverA3> drivers = context.driverService().todos();
				assertEquals(1, drivers.size());
				assertEquals("TokenLegado", drivers.get(0).nome());
				assertTrue(drivers.get(0).padrao());
				// segunda chamada não duplica nem reimporta
				assertEquals(0, context.driverService().importarLegadoSeNecessario(tempDir));
				assertEquals(1, context.driverService().todos().size());
			} finally {
				context.close();
			}
		}
	}

	@Test
	void descobertaDeveRetornarApenasArquivosExistentes() throws Exception {
		Path lib = criarBiblioteca("libdescoberta.so");
		DriverDiscovery discovery = new DriverDiscovery(List.of(
				lib.toAbsolutePath().toString(),
				tempDir.resolve("nao-existe.so").toAbsolutePath().toString()));
		List<DriverDiscovery.DriverCandidato> candidatos = discovery.descobrir();
		assertEquals(1, candidatos.size());
		assertEquals(lib.toAbsolutePath().normalize().toString(), candidatos.get(0).libraryPath());

		Properties props = new Properties();
		props.setProperty("linux.libraries", lib.toAbsolutePath() + "," + tempDir.resolve("x.so"));
		DriverDiscovery porProps = new DriverDiscovery("Linux", java.util.Map.of(), props);
		assertEquals(1, porProps.descobrir().size());
	}

	@Test
	void pkcs11ConfigWriterDeveRejeitarQuebraDeLinha() throws Exception {
		Path lib = criarBiblioteca("libquebra.so");
		Pkcs11ConfigWriter writer = new Pkcs11ConfigWriter(tempDir.resolve("pkcs11"));
		DriverA3 driver = new DriverA3(1, "Driver", lib + "\nslot = 9", false, DriverA3.ORIGEM_MANUAL, null);
		assertThrows(CertificadoException.class, () -> writer.escrever(driver, "", "0"));
		Pkcs11ConfigWriter.Configuracao config = writer.escrever(
				new DriverA3(2, "ok", lib.toString(), false, DriverA3.ORIGEM_MANUAL, null), "", "0");
		assertNotNull(config);
		assertTrue(Files.readString(config.arquivo()).contains("slotListIndex = 0"));
	}

	private Path criarBiblioteca(String nome) throws Exception {
		Path lib = tempDir.resolve(nome);
		Files.writeString(lib, "fake");
		return lib;
	}
}
