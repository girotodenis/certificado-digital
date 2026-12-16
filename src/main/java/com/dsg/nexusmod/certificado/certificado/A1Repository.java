package com.dsg.nexusmod.certificado.certificado;

import java.util.List;

import com.dsg.nexusmod.certificado.driver.A1Registro;
import com.dsg.nexusmod.osgi.UnitOfWork;

/**
 * Persistência SQLite dos arquivos A1 importados.
 */
public class A1Repository {

	private final UnitOfWork unitOfWork;

	public A1Repository(UnitOfWork unitOfWork) {
		if (unitOfWork == null) {
			throw new IllegalArgumentException("unitOfWork não pode ser nulo");
		}
		this.unitOfWork = unitOfWork;
	}

	public List<A1Registro> listar() {
		return unitOfWork.queryRows(
				"SELECT id, nome, arquivo, tipo, sha256, criado_em FROM certificado_a1 "
						+ "ORDER BY nome COLLATE NOCASE",
				row -> new A1Registro(
						row.longValue("id") == null ? 0L : row.longValue("id"),
						row.string("nome"),
						row.string("arquivo"),
						row.string("tipo"),
						row.string("sha256"),
						row.string("criado_em")));
	}

	public A1Registro buscarPorId(long id) {
		List<A1Registro> encontrados = unitOfWork.queryRows(
				"SELECT id, nome, arquivo, tipo, sha256, criado_em FROM certificado_a1 WHERE id = ?",
				row -> new A1Registro(
						row.longValue("id") == null ? 0L : row.longValue("id"),
						row.string("nome"),
						row.string("arquivo"),
						row.string("tipo"),
						row.string("sha256"),
						row.string("criado_em")),
				id);
		return encontrados.isEmpty() ? null : encontrados.get(0);
	}

	public A1Registro buscarPorSha256(String sha256) {
		List<A1Registro> encontrados = unitOfWork.queryRows(
				"SELECT id, nome, arquivo, tipo, sha256, criado_em FROM certificado_a1 WHERE sha256 = ?",
				row -> new A1Registro(
						row.longValue("id") == null ? 0L : row.longValue("id"),
						row.string("nome"),
						row.string("arquivo"),
						row.string("tipo"),
						row.string("sha256"),
						row.string("criado_em")),
				sha256);
		return encontrados.isEmpty() ? null : encontrados.get(0);
	}

	public long inserir(String nome, String arquivoRelativo, String tipo, String sha256, String criadoEm) {
		unitOfWork.update(
				"INSERT INTO certificado_a1 (nome, arquivo, tipo, sha256, criado_em) VALUES (?, ?, ?, ?, ?)",
				nome, arquivoRelativo, tipo, sha256, criadoEm);
		List<Long> ids = unitOfWork.queryRows(
				"SELECT last_insert_rowid() AS id",
				row -> row.longValue("id"));
		return ids.isEmpty() || ids.get(0) == null ? 0L : ids.get(0);
	}

	public void remover(long id) {
		unitOfWork.update("DELETE FROM certificado_a1 WHERE id = ?", id);
	}
}
