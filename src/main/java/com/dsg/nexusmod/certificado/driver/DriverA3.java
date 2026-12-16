package com.dsg.nexusmod.certificado.driver;

/**
 * Driver PKCS#11 cadastrado para tokens A3.
 */
public record DriverA3(long id, String nome, String libraryPath, boolean padrao, String origem, String criadoEm) {

	public static final String ORIGEM_AUTO = "AUTO";
	public static final String ORIGEM_MANUAL = "MANUAL";

	public DriverA3 comPadrao(boolean novoPadrao) {
		return new DriverA3(id, nome, libraryPath, novoPadrao, origem, criadoEm);
	}
}
