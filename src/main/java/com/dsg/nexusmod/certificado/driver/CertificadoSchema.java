package com.dsg.nexusmod.certificado.driver;

import com.dsg.nexusmod.osgi.UnitOfWork;

/**
 * Criação idempotente das tabelas SQLite do plugin.
 */
public final class CertificadoSchema {

	private CertificadoSchema() {
	}

	public static void garantir(UnitOfWork unitOfWork) {
		unitOfWork.update("CREATE TABLE IF NOT EXISTS certificado_driver ("
				+ "id INTEGER PRIMARY KEY AUTOINCREMENT, "
				+ "nome TEXT NOT NULL, "
				+ "library_path TEXT NOT NULL UNIQUE, "
				+ "padrao INTEGER NOT NULL DEFAULT 0, "
				+ "origem TEXT NOT NULL DEFAULT 'MANUAL', "
				+ "criado_em TEXT NOT NULL)");
		unitOfWork.update("CREATE TABLE IF NOT EXISTS certificado_a1 ("
				+ "id INTEGER PRIMARY KEY AUTOINCREMENT, "
				+ "nome TEXT NOT NULL, "
				+ "arquivo TEXT NOT NULL UNIQUE, "
				+ "tipo TEXT NOT NULL, "
				+ "sha256 TEXT NOT NULL, "
				+ "criado_em TEXT NOT NULL)");
		unitOfWork.update("CREATE TABLE IF NOT EXISTS certificado_meta ("
				+ "chave TEXT PRIMARY KEY, "
				+ "valor TEXT)");
	}
}
