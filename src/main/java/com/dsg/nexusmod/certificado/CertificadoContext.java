package com.dsg.nexusmod.certificado;

import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.certificado.api.CertificadoDigitalApiImpl;
import com.dsg.nexusmod.certificado.assinatura.AssinaturaService;
import com.dsg.nexusmod.certificado.assinatura.ValidacaoService;
import com.dsg.nexusmod.certificado.certificado.A1Repository;
import com.dsg.nexusmod.certificado.certificado.A1Service;
import com.dsg.nexusmod.certificado.certificado.CertificadoManager;
import com.dsg.nexusmod.certificado.certificado.CertificadoService;
import com.dsg.nexusmod.certificado.driver.CertificadoSchema;
import com.dsg.nexusmod.certificado.driver.DriverDiscovery;
import com.dsg.nexusmod.certificado.driver.DriverRepository;
import com.dsg.nexusmod.certificado.driver.DriverService;
import com.dsg.nexusmod.certificado.driver.Pkcs11ConfigWriter;
import com.dsg.nexusmod.certificado.settings.CertificadoSettings;
import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.PluginServices;

/**
 * Grafo de dependências do plugin, criado no carregamento e descartado no
 * unload (sem singletons ou campos estáticos).
 */
public final class CertificadoContext implements AutoCloseable {

	public static final String SESSION_KEY = "certificado-digital.context";

	private static final Logger log = LoggerFactory.getLogger(CertificadoContext.class);

	private final PluginServices services;
	private final Path pluginDir;
	private final Path a1Dir;
	private final Path pkcs11Dir;
	private final CertificadoSettings settings;
	private final DriverRepository driverRepository;
	private final A1Repository a1Repository;
	private final DriverDiscovery driverDiscovery;
	private final Pkcs11ConfigWriter pkcs11ConfigWriter;
	private final DriverService driverService;
	private final A1Service a1Service;
	private final CertificadoService certificadoService;
	private final AssinaturaService assinaturaService;
	private final ValidacaoService validacaoService;
	private final CertificadoManager certificadoManager;
	private final CertificadoDigitalApiImpl api;
	private final AtomicBoolean closed = new AtomicBoolean(false);

	private CertificadoContext(PluginServices services) {
		this.services = services;
		HostEnvironment environment = services.environment();
		Path appHome = environment.getAppHome();
		this.pluginDir = appHome.resolve(CertificadoSettings.NAMESPACE);
		this.a1Dir = pluginDir.resolve("a1");
		this.pkcs11Dir = pluginDir.resolve("pkcs11");
		this.settings = new CertificadoSettings(services.settings());

		CertificadoSchema.garantir(services.unitOfWork());
		this.driverRepository = new DriverRepository(services.unitOfWork());
		this.a1Repository = new A1Repository(services.unitOfWork());
		this.driverDiscovery = new DriverDiscovery();
		this.pkcs11ConfigWriter = new Pkcs11ConfigWriter(pkcs11Dir);
		this.driverService = new DriverService(driverRepository, driverDiscovery, pkcs11ConfigWriter, settings);
		this.a1Service = new A1Service(a1Dir, a1Repository);
		this.certificadoService = new CertificadoService();
		this.assinaturaService = new AssinaturaService(settings);
		this.validacaoService = new ValidacaoService(settings);
		this.certificadoManager = new CertificadoManager(a1Service, driverService,
				certificadoService, assinaturaService);
		this.api = new CertificadoDigitalApiImpl(certificadoManager, a1Service, driverService,
				settings, validacaoService);

		try {
			driverService.importarLegadoSeNecessario(appHome);
		} catch (RuntimeException e) {
			log.warn("Falha ao importar a configuração legada de drivers: {}", e.getMessage());
		}
	}

	public static CertificadoContext criar(PluginServices services) {
		if (services == null) {
			throw new IllegalArgumentException("PluginServices não informado.");
		}
		return new CertificadoContext(services);
	}

	public PluginServices services() {
		return services;
	}

	public Path getPluginDir() {
		return pluginDir;
	}

	public Path getA1Dir() {
		return a1Dir;
	}

	public Path getPkcs11Dir() {
		return pkcs11Dir;
	}

	public CertificadoSettings settings() {
		return settings;
	}

	public DriverRepository driverRepository() {
		return driverRepository;
	}

	public A1Repository a1Repository() {
		return a1Repository;
	}

	public DriverDiscovery driverDiscovery() {
		return driverDiscovery;
	}

	public Pkcs11ConfigWriter pkcs11ConfigWriter() {
		return pkcs11ConfigWriter;
	}

	public DriverService driverService() {
		return driverService;
	}

	public A1Service a1Service() {
		return a1Service;
	}

	public CertificadoService certificadoService() {
		return certificadoService;
	}

	public AssinaturaService assinaturaService() {
		return assinaturaService;
	}

	public ValidacaoService validacaoService() {
		return validacaoService;
	}

	public CertificadoManager certificadoManager() {
		return certificadoManager;
	}

	public CertificadoDigitalApiImpl api() {
		return api;
	}

	public static boolean isWindows() {
		return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
	}

	public boolean isClosed() {
		return closed.get();
	}

	@Override
	public void close() {
		if (!closed.compareAndSet(false, true)) {
			return;
		}
		pkcs11ConfigWriter.removerTodos();
	}
}
