package com.dsg.nexusmod.certificado.driver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.certificado.certificado.CertificadoException;
import com.dsg.nexusmod.certificado.settings.CertificadoSettings;

/**
 * Gera arquivos de configuração do provedor SunPKCS11 em diretório do plugin,
 * nunca relativo ao diretório de trabalho do processo.
 */
public class Pkcs11ConfigWriter {

	private static final Logger log = LoggerFactory.getLogger(Pkcs11ConfigWriter.class);

	public record Configuracao(Path arquivo, String nomeProvider) {
	}

	private final Path diretorio;

	public Pkcs11ConfigWriter(Path diretorio) {
		if (diretorio == null) {
			throw new IllegalArgumentException("diretorio não pode ser nulo");
		}
		this.diretorio = diretorio.toAbsolutePath().normalize();
	}

	public Path getDiretorio() {
		return diretorio;
	}

	public Configuracao escrever(DriverA3 driver, CertificadoSettings settings) {
		return escrever(driver, settings.slot(), settings.slotListIndex());
	}

	public Configuracao escrever(DriverA3 driver, String slot, String slotListIndex) {
		if (driver == null || driver.libraryPath() == null || driver.libraryPath().isBlank()) {
			throw new CertificadoException("Driver PKCS#11 inválido.");
		}
		String library = driver.libraryPath().trim();
		validarLinha(library, "biblioteca PKCS#11");
		String chave = chaveDriver(driver);
		String nomeProvider = "CertificadoDigital_" + chave;
		validarLinha(nomeProvider, "nome do provedor");

		String slotLimpo = slot == null ? "" : slot.trim();
		String slotListIndexLimpo = slotListIndex == null ? "" : slotListIndex.trim();
		StringBuilder conteudo = new StringBuilder();
		conteudo.append("name = ").append(nomeProvider).append('\n');
		conteudo.append("library = ").append(library).append('\n');
		if (!slotLimpo.isEmpty()) {
			conteudo.append("slot = ").append(validarNumero(slotLimpo, "slot")).append('\n');
		} else {
			String indice = slotListIndexLimpo.isEmpty()
					? CertificadoSettings.SLOT_LIST_INDEX_PADRAO
					: slotListIndexLimpo;
			conteudo.append("slotListIndex = ").append(validarNumero(indice, "slotListIndex")).append('\n');
		}

		try {
			Files.createDirectories(diretorio);
			Path arquivo = arquivoConfig(driver);
			Files.writeString(arquivo, conteudo.toString(), StandardCharsets.UTF_8,
					StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
			return new Configuracao(arquivo, nomeProvider);
		} catch (IOException e) {
			throw new CertificadoException("Não foi possível gravar a configuração PKCS#11.", e);
		}
	}

	public void remover(DriverA3 driver) {
		if (driver == null) {
			return;
		}
		Path arquivo = arquivoConfig(driver);
		try {
			Files.deleteIfExists(arquivo);
		} catch (IOException e) {
			log.warn("Não foi possível remover a configuração PKCS#11 {}: {}", arquivo, e.getMessage());
		}
	}

	public void removerTodos() {
		if (!Files.isDirectory(diretorio)) {
			return;
		}
		try (Stream<Path> arquivos = Files.list(diretorio)) {
			arquivos.filter(path -> path.getFileName().toString().startsWith("pkcs11-")
					&& path.getFileName().toString().endsWith(".cfg"))
					.forEach(path -> {
						try {
							Files.deleteIfExists(path);
						} catch (IOException e) {
							log.warn("Não foi possível remover {}: {}", path, e.getMessage());
						}
					});
		} catch (IOException e) {
			log.warn("Não foi possível limpar o diretório PKCS#11 {}: {}", diretorio, e.getMessage());
		}
	}

	private Path arquivoConfig(DriverA3 driver) {
		return diretorio.resolve("pkcs11-" + chaveDriver(driver) + ".cfg");
	}

	private static String chaveDriver(DriverA3 driver) {
		if (driver.id() > 0) {
			return String.valueOf(driver.id());
		}
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			byte[] hash = digest.digest(driver.libraryPath().getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(hash, 0, 6);
		} catch (NoSuchAlgorithmException e) {
			throw new CertificadoException("Algoritmo SHA-256 indisponível.", e);
		}
	}

	private static String validarNumero(String valor, String campo) {
		if (!valor.matches("\\d{1,10}")) {
			throw new CertificadoException("Valor inválido para " + campo + ": " + valor);
		}
		return valor;
	}

	private static void validarLinha(String valor, String campo) {
		if (valor == null || valor.isBlank() || valor.indexOf('\n') >= 0 || valor.indexOf('\r') >= 0) {
			throw new CertificadoException("Valor inválido para " + campo + ".");
		}
	}
}
