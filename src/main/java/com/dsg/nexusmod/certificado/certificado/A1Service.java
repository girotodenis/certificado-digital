package com.dsg.nexusmod.certificado.certificado;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.certificado.driver.A1Registro;

/**
 * Importação, remoção e resolução de arquivos A1 gerenciados pelo plugin.
 */
public class A1Service {

	private static final Logger log = LoggerFactory.getLogger(A1Service.class);

	private final Path diretorioA1;
	private final A1Repository repository;

	public A1Service(Path diretorioA1, A1Repository repository) {
		this.diretorioA1 = (diretorioA1 == null ? Path.of("certificado-digital", "a1") : diretorioA1)
				.toAbsolutePath().normalize();
		this.repository = repository;
	}

	public Path getDiretorio() {
		return diretorioA1;
	}

	public List<A1Registro> listar() {
		return repository.listar();
	}

	public A1Registro buscar(long id) {
		return repository.buscarPorId(id);
	}

	public A1Registro importar(Path arquivoOrigem, String nomeAmigavel) {
		if (arquivoOrigem == null || !Files.isRegularFile(arquivoOrigem)) {
			throw new CertificadoException("Arquivo do certificado A1 não encontrado.");
		}
		if (!Files.isReadable(arquivoOrigem)) {
			throw new CertificadoException("Sem permissão de leitura no arquivo do certificado A1.");
		}
		String nome = nomeAmigavel == null || nomeAmigavel.isBlank()
				? arquivoOrigem.getFileName().toString()
				: nomeAmigavel.trim();
		byte[] bytes;
		try {
			bytes = Files.readAllBytes(arquivoOrigem);
		} catch (IOException e) {
			throw new CertificadoException("Não foi possível ler o arquivo do certificado A1.", e);
		}
		if (bytes.length == 0) {
			throw new CertificadoException("Arquivo do certificado A1 está vazio.");
		}
		String sha256 = sha256(bytes);
		A1Registro existente = repository.buscarPorSha256(sha256);
		if (existente != null) {
			throw new CertificadoException("Este arquivo A1 já foi importado como \"" + existente.nome() + "\".");
		}
		String tipo = A1KeyStore.detectarTipo(arquivoOrigem);
		String extensao = extensao(arquivoOrigem, tipo);
		String arquivoRelativo = "a1-" + UUID.randomUUID() + extensao;
		Path destino = resolverSeguro(arquivoRelativo);
		try {
			Files.createDirectories(diretorioA1);
			restringirPermissoesDiretorio(diretorioA1);
			Files.write(destino, bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
			restringirPermissoesArquivo(destino);
		} catch (IOException e) {
			throw new CertificadoException("Não foi possível copiar o arquivo A1 para o diretório do plugin.", e);
		}
		String criadoEm = Instant.now().toString();
		try {
			long id = repository.inserir(nome, arquivoRelativo, tipo, sha256, criadoEm);
			if (id > 0) {
				A1Registro criado = repository.buscarPorId(id);
				if (criado != null) {
					return criado;
				}
			}
			return new A1Registro(id, nome, arquivoRelativo, tipo, sha256, criadoEm);
		} catch (RuntimeException e) {
			try {
				Files.deleteIfExists(destino);
			} catch (IOException ignored) {
				log.warn("Não foi possível remover o arquivo A1 após falha no cadastro: {}", destino);
			}
			throw e;
		}
	}

	public void remover(long id) {
		A1Registro registro = repository.buscarPorId(id);
		if (registro == null) {
			throw new CertificadoException("Certificado A1 não encontrado.");
		}
		Path arquivo = resolverArquivo(registro);
		try {
			Files.deleteIfExists(arquivo);
		} catch (IOException e) {
			throw new CertificadoException("Não foi possível remover o arquivo A1 gerenciado.", e);
		}
		repository.remover(id);
	}

	public Path resolverArquivo(A1Registro registro) {
		if (registro == null || registro.arquivo() == null) {
			throw new CertificadoException("Registro de certificado A1 inválido.");
		}
		return resolverSeguro(registro.arquivo());
	}

	public A1KeyStore abrir(A1Registro registro, char[] senha) {
		Path arquivo = resolverArquivo(registro);
		if (!Files.isRegularFile(arquivo)) {
			throw new CertificadoException("O arquivo A1 gerenciado não existe mais no diretório do plugin.");
		}
		A1KeyStore keyStore = new A1KeyStore(arquivo, registro.tipo());
		keyStore.load(senha);
		return keyStore;
	}

	private Path resolverSeguro(String arquivoRelativo) {
		Path base = diretorioA1;
		Path resolvido = base.resolve(arquivoRelativo).normalize();
		if (!resolvido.startsWith(base)) {
			throw new CertificadoException("Caminho de certificado A1 inválido.");
		}
		return resolvido;
	}

	private static String extensao(Path arquivoOrigem, String tipo) {
		String nome = arquivoOrigem.getFileName().toString().toLowerCase(Locale.ROOT);
		if (A1KeyStore.TIPO_JKS.equals(tipo)) {
			return ".jks";
		}
		if (nome.endsWith(".pfx")) {
			return ".pfx";
		}
		if (nome.endsWith(".p12")) {
			return ".p12";
		}
		return ".p12";
	}

	private static String sha256(byte[] bytes) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
		} catch (NoSuchAlgorithmException e) {
			throw new CertificadoException("Algoritmo SHA-256 indisponível.", e);
		}
	}

	private static void restringirPermissoesDiretorio(Path diretorio) {
		try {
			Files.setPosixFilePermissions(diretorio, PosixFilePermissions.fromString("rwx------"));
		} catch (UnsupportedOperationException | IOException e) {
			log.debug("Permissões POSIX não aplicadas ao diretório {}: {}", diretorio, e.getMessage());
		}
	}

	private static void restringirPermissoesArquivo(Path arquivo) {
		try {
			Files.setPosixFilePermissions(arquivo, PosixFilePermissions.fromString("rw-------"));
		} catch (UnsupportedOperationException | IOException e) {
			log.debug("Permissões POSIX não aplicadas ao arquivo {}: {}", arquivo, e.getMessage());
		}
	}
}
