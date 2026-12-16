package com.dsg.nexusmod.certificado.driver;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Descoberta, sob demanda, de bibliotecas PKCS#11 conhecidas para o sistema
 * operacional corrente.
 */
public class DriverDiscovery {

	private static final Logger log = LoggerFactory.getLogger(DriverDiscovery.class);

	public record DriverCandidato(String nome, String libraryPath) {
	}

	private final List<String> candidates;

	public DriverDiscovery() {
		this(System.getProperty("os.name", ""), System.getenv(), carregarProperties());
	}

	public DriverDiscovery(String osName, Map<String, String> env, Properties properties) {
		this(buildCandidates(osName, env, properties));
	}

	public DriverDiscovery(List<String> candidatePaths) {
		this.candidates = candidatePaths == null ? List.of() : List.copyOf(candidatePaths);
	}

	public List<DriverCandidato> descobrir() {
		List<DriverCandidato> encontrados = new ArrayList<>();
		Set<String> vistos = new LinkedHashSet<>();
		for (String candidate : candidates) {
			if (candidate == null || candidate.isBlank()) {
				continue;
			}
			Path path;
			try {
				path = Path.of(candidate).toAbsolutePath().normalize();
			} catch (RuntimeException e) {
				log.debug("Caminho PKCS#11 inválido ignorado: {}", candidate);
				continue;
			}
			if (!Files.isRegularFile(path)) {
				continue;
			}
			String chave = path.toString();
			if (vistos.add(chave)) {
				encontrados.add(new DriverCandidato(nomeSugerido(path), chave));
			}
		}
		return encontrados;
	}

	private static Properties carregarProperties() {
		Properties properties = new Properties();
		try (InputStream in = DriverDiscovery.class.getResourceAsStream("/drivers-pkcs11.properties")) {
			if (in != null) {
				properties.load(in);
			}
		} catch (IOException e) {
			log.warn("Não foi possível carregar drivers-pkcs11.properties: {}", e.getMessage());
		}
		return properties;
	}

	private static List<String> buildCandidates(String osName, Map<String, String> env, Properties properties) {
		if (properties == null) {
			return List.of();
		}
		String os = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
		String chave;
		if (os.contains("win")) {
			chave = "windows.libraries";
		} else if (os.contains("mac") || os.contains("darwin")) {
			chave = "mac.libraries";
		} else {
			chave = "linux.libraries";
		}
		String lista = properties.getProperty(chave, "");
		if (lista.isBlank()) {
			return List.of();
		}
		List<String> resultado = new ArrayList<>();
		for (String item : lista.split(",")) {
			String resolved = item.trim();
			if (resolved.isEmpty()) {
				continue;
			}
			if (env != null) {
				for (Map.Entry<String, String> entry : env.entrySet()) {
					if (entry.getValue() != null) {
						resolved = resolved.replace("${" + entry.getKey() + "}", entry.getValue());
					}
				}
			}
			if (resolved.contains("${")) {
				continue;
			}
			resultado.add(resolved);
		}
		return resultado;
	}

	private static String nomeSugerido(Path path) {
		String file = path.getFileName().toString();
		String lower = file.toLowerCase(Locale.ROOT);
		if (lower.contains("opensc")) {
			return "OpenSC PKCS#11";
		}
		if (lower.contains("etoken")) {
			return "SafeNet eToken";
		}
		if (lower.contains("aet") || lower.contains("epsng")) {
			return "AET PKCS#11";
		}
		if (lower.contains("wdpkcs")) {
			return "Watchdata PKCS#11";
		}
		if (lower.contains("gclib")) {
			return "Gemplus PKCS#11";
		}
		return file;
	}
}
