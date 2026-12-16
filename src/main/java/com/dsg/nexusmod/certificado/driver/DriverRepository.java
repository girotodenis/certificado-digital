package com.dsg.nexusmod.certificado.driver;

import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.certificado.certificado.CertificadoException;
import com.dsg.nexusmod.osgi.UnitOfWork;

/**
 * Persistência SQLite de drivers PKCS#11 e metadados diversos.
 */
public class DriverRepository {

	private static final Logger log = LoggerFactory.getLogger(DriverRepository.class);

	private final UnitOfWork unitOfWork;

	public DriverRepository(UnitOfWork unitOfWork) {
		if (unitOfWork == null) {
			throw new IllegalArgumentException("unitOfWork não pode ser nulo");
		}
		this.unitOfWork = unitOfWork;
	}

	public List<DriverA3> listar() {
		return unitOfWork.queryRows(
				"SELECT id, nome, library_path, padrao, origem, criado_em "
						+ "FROM certificado_driver ORDER BY padrao DESC, nome COLLATE NOCASE",
				row -> new DriverA3(
						row.longValue("id") == null ? 0L : row.longValue("id"),
						row.string("nome"),
						row.string("library_path"),
						Long.valueOf(1L).equals(row.longValue("padrao")),
						row.string("origem"),
						row.string("criado_em")));
	}

	public DriverA3 buscarPorId(long id) {
		List<DriverA3> encontrados = unitOfWork.queryRows(
				"SELECT id, nome, library_path, padrao, origem, criado_em FROM certificado_driver WHERE id = ?",
				row -> new DriverA3(
						row.longValue("id") == null ? 0L : row.longValue("id"),
						row.string("nome"),
						row.string("library_path"),
						Long.valueOf(1L).equals(row.longValue("padrao")),
						row.string("origem"),
						row.string("criado_em")),
				id);
		return encontrados.isEmpty() ? null : encontrados.get(0);
	}

	public DriverA3 buscarPorLibraryPath(String libraryPath) {
		List<DriverA3> encontrados = unitOfWork.queryRows(
				"SELECT id, nome, library_path, padrao, origem, criado_em "
						+ "FROM certificado_driver WHERE library_path = ?",
				row -> new DriverA3(
						row.longValue("id") == null ? 0L : row.longValue("id"),
						row.string("nome"),
						row.string("library_path"),
						Long.valueOf(1L).equals(row.longValue("padrao")),
						row.string("origem"),
						row.string("criado_em")),
				libraryPath);
		return encontrados.isEmpty() ? null : encontrados.get(0);
	}

	public DriverA3 adicionar(String nome, String libraryPath, String origem) {
		if (libraryPath == null || libraryPath.isBlank()) {
			throw new CertificadoException("Caminho da biblioteca PKCS#11 não informado.");
		}
		if (nome == null || nome.isBlank()) {
			throw new CertificadoException("Nome do driver PKCS#11 não informado.");
		}
		if (buscarPorLibraryPath(libraryPath) != null) {
			throw new CertificadoException("Driver PKCS#11 já cadastrado: " + libraryPath);
		}
		String criadoEm = Instant.now().toString();
		String origemFinal = origem == null || origem.isBlank() ? DriverA3.ORIGEM_MANUAL : origem;
		unitOfWork.update(
				"INSERT INTO certificado_driver (nome, library_path, padrao, origem, criado_em) "
						+ "VALUES (?, ?, 0, ?, ?)",
				nome.trim(), libraryPath, origemFinal, criadoEm);
		DriverA3 criado = buscarPorLibraryPath(libraryPath);
		if (criado == null) {
			throw new CertificadoException("Não foi possível cadastrar o driver PKCS#11.");
		}
		return criado;
	}

	public void remover(long id) {
		unitOfWork.update("DELETE FROM certificado_driver WHERE id = ?", id);
	}

	public void definirPadrao(long id) {
		unitOfWork.begin();
		try {
			int atualizados = unitOfWork.update("UPDATE certificado_driver SET padrao = 1 WHERE id = ?", id);
			if (atualizados == 0) {
				throw new CertificadoException("Driver PKCS#11 não encontrado.");
			}
			unitOfWork.update("UPDATE certificado_driver SET padrao = 0 WHERE id <> ?", id);
			unitOfWork.commit();
		} catch (RuntimeException e) {
			try {
				unitOfWork.rollback();
			} catch (RuntimeException rollbackError) {
				log.warn("Falha ao reverter transação de driver padrão: {}", rollbackError.getMessage());
			}
			throw e;
		}
	}

	public String getMeta(String chave) {
		List<String> valores = unitOfWork.queryRows(
				"SELECT valor FROM certificado_meta WHERE chave = ?",
				row -> row.string("valor"),
				chave);
		return valores.isEmpty() ? null : valores.get(0);
	}

	public void setMeta(String chave, String valor) {
		unitOfWork.update(
				"INSERT INTO certificado_meta (chave, valor) VALUES (?, ?) "
						+ "ON CONFLICT(chave) DO UPDATE SET valor = excluded.valor",
				chave, valor);
	}
}
