package com.dsg.nexusmod.certificado.certificado;

import com.dsg.nexusmod.certificado.api.CertificadoInfo;
import com.dsg.nexusmod.certificado.driver.A1Registro;
import com.dsg.nexusmod.certificado.driver.DriverA3;

/**
 * Snapshot da seleção atual de certificado na tela (sem guardar senha/PIN ou
 * chave privada).
 */
public record SelecaoCertificado(Origem origem, long referenciaId, String alias, String idApi, String rotulo,
		CertificadoInfo snapshot) {

	public enum Origem {
		A1, PKCS11, WINDOWS_MY
	}

	public static SelecaoCertificado a1(A1Registro registro, String alias, CertificadoInfo snapshot) {
		return new SelecaoCertificado(Origem.A1, registro.id(), alias, "a1:" + registro.id(),
				"A1: " + registro.nome(), snapshot);
	}

	public static SelecaoCertificado pkcs11(DriverA3 driver, String alias, CertificadoInfo snapshot) {
		return new SelecaoCertificado(Origem.PKCS11, driver.id(), alias, "a3:" + driver.id(),
				"A3: " + driver.nome(), snapshot);
	}

	public static SelecaoCertificado windowsMy(String alias, CertificadoInfo snapshot) {
		return new SelecaoCertificado(Origem.WINDOWS_MY, 0L, alias, "windows-my",
				"Windows-MY", snapshot);
	}
}
