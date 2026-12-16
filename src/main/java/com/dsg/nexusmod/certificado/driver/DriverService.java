package com.dsg.nexusmod.certificado.driver;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Properties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.certificado.certificado.CertificadoException;
import com.dsg.nexusmod.certificado.settings.CertificadoSettings;

/**
 * Regras de cadastro, descoberta, remoção e escolha do driver PKCS#11 padrão.
 */
public class DriverService {

	private static final Logger log = LoggerFactory.getLogger(DriverService.class);
	private static final String META_LEGADO_IMPORTADO = "legado.drivers.importado";

	private final DriverRepository repository;
	private final DriverDiscovery discovery;
	private final Pkcs11ConfigWriter configWriter;
	private final CertificadoSettings settings;

	public DriverService(DriverRepository repository, DriverDiscovery discovery,
			Pkcs11ConfigWriter configWriter, CertificadoSettings settings) {
		this.repository = repository;
		this.discovery = discovery;
		this.configWriter = configWriter;
		this.settings = settings;
	}

	public List<DriverA3> todos() {
		return repository.listar();
	}

	public DriverA3 buscar(long id) {
		return repository.buscarPorId(id);
	}

	public DriverA3 driverPadrao() {
		List<DriverA3> lista = repository.listar();
		if (lista.isEmpty()) {
			return null;
		}
		String override = settings.libraryPadrao();
		if (!override.isBlank()) {
			for (DriverA3 driver : lista) {
				if (driver.libraryPath().equalsIgnoreCase(override)) {
					return driver;
				}
			}
			log.warn("pkcs11.libraryPadrao não corresponde a nenhum driver cadastrado; usando o driver padrão do banco.");
		}
		for (DriverA3 driver : lista) {
			if (driver.padrao()) {
				return driver;
			}
		}
		DriverA3 primeiro = lista.get(0);
		repository.definirPadrao(primeiro.id());
		return primeiro.comPadrao(true);
	}

	public DriverA3 adicionar(String nome, String libraryPath) {
		if (libraryPath == null || libraryPath.isBlank()) {
			throw new CertificadoException("Informe o caminho da biblioteca PKCS#11.");
		}
		Path path;
		try {
			path = Path.of(libraryPath.trim()).toAbsolutePath().normalize();
		} catch (RuntimeException e) {
			throw new CertificadoException("Caminho da biblioteca PKCS#11 inválido.");
		}
		if (!Files.isRegularFile(path)) {
			throw new CertificadoException("Arquivo da biblioteca PKCS#11 não encontrado: " + path);
		}
		String nomeFinal = nome == null || nome.isBlank() ? path.getFileName().toString() : nome.trim();
		boolean primeiro = repository.listar().isEmpty();
		DriverA3 criado = repository.adicionar(nomeFinal, path.toString(), DriverA3.ORIGEM_MANUAL);
		if (primeiro) {
			repository.definirPadrao(criado.id());
			criado = criado.comPadrao(true);
		}
		return criado;
	}

	public void remover(DriverA3 driver) {
		if (driver == null) {
			throw new CertificadoException("Driver PKCS#11 não informado.");
		}
		List<DriverA3> lista = repository.listar();
		if (lista.size() <= 1) {
			throw new CertificadoException("Não é possível remover o único driver PKCS#11 cadastrado.");
		}
		repository.remover(driver.id());
		configWriter.remover(driver);
		List<DriverA3> restantes = repository.listar();
		if (!restantes.isEmpty() && restantes.stream().noneMatch(DriverA3::padrao)) {
			repository.definirPadrao(restantes.get(0).id());
		}
	}

	public void definirPadrao(DriverA3 driver) {
		if (driver == null) {
			throw new CertificadoException("Driver PKCS#11 não informado.");
		}
		repository.definirPadrao(driver.id());
	}

	public Pkcs11ConfigWriter.Configuracao prepararConfiguracao(DriverA3 driver) {
		if (driver == null) {
			throw new CertificadoException("Nenhum driver PKCS#11 cadastrado.");
		}
		return configWriter.escrever(driver, settings);
	}

	public List<DriverDiscovery.DriverCandidato> candidatosDescoberta() {
		return discovery.descobrir();
	}

	public int descobrirAutomaticamente() {
		if (!settings.isDescobertaAutomatica()) {
			return 0;
		}
		return importarCandidatos(discovery.descobrir());
	}

	public int descobrirManualmente() {
		return importarCandidatos(discovery.descobrir());
	}

	private int importarCandidatos(List<DriverDiscovery.DriverCandidato> candidatos) {
		int adicionados = 0;
		for (DriverDiscovery.DriverCandidato candidato : candidatos) {
			if (repository.buscarPorLibraryPath(candidato.libraryPath()) != null) {
				continue;
			}
			boolean primeiro = repository.listar().isEmpty();
			DriverA3 criado = repository.adicionar(candidato.nome(), candidato.libraryPath(),
					DriverA3.ORIGEM_AUTO);
			if (primeiro || repository.listar().stream().noneMatch(DriverA3::padrao)) {
				repository.definirPadrao(criado.id());
			}
			adicionados++;
		}
		return adicionados;
	}

	public int importarLegadoSeNecessario(Path appHome) {
		if (repository.getMeta(META_LEGADO_IMPORTADO) != null) {
			return 0;
		}
		Path arquivo = appHome.resolve("config").resolve("drivers_carregados.properties");
		if (!Files.isRegularFile(arquivo)) {
			return 0;
		}
		Properties properties = new Properties();
		try (InputStream in = Files.newInputStream(arquivo)) {
			properties.load(in);
		} catch (IOException e) {
			log.warn("Não foi possível ler o arquivo legado de drivers: {}", e.getMessage());
			return 0;
		}
		int importados = 0;
		Long padraoId = null;
		for (String nome : properties.stringPropertyNames()) {
			String valor = properties.getProperty(nome);
			if (valor == null || valor.isBlank()) {
				continue;
			}
			String[] partes = valor.trim().split("\\s+");
			String caminho = partes[0];
			Path path;
			try {
				path = Path.of(caminho).toAbsolutePath().normalize();
			} catch (RuntimeException e) {
				continue;
			}
			if (!Files.isRegularFile(path) || repository.buscarPorLibraryPath(path.toString()) != null) {
				continue;
			}
			DriverA3 criado = repository.adicionar(nome, path.toString(), DriverA3.ORIGEM_MANUAL);
			importados++;
			if (partes.length > 1 && partes[1].contains("*")) {
				padraoId = criado.id();
			}
		}
		List<DriverA3> lista = repository.listar();
		if (padraoId != null) {
			repository.definirPadrao(padraoId);
		} else if (!lista.isEmpty() && lista.stream().noneMatch(DriverA3::padrao)) {
			repository.definirPadrao(lista.get(0).id());
		}
		repository.setMeta(META_LEGADO_IMPORTADO, Instant.now().toString());
		return importados;
	}
}
