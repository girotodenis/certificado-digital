package com.dsg.nexusmod.certificado.api;

/**
 * Callback da aplicação consumidora para obter senha (A1) ou PIN (A3) apenas
 * durante a operação. O array retornado é limpo pelo plugin após o uso.
 */
@FunctionalInterface
public interface ProvedorCredenciais {

	char[] solicitar(CredencialSolicitacao solicitacao);

	static ProvedorCredenciais vazio() {
		return solicitacao -> null;
	}
}
