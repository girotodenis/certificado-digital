package com.dsg.nexusmod.certificado.util;

/**
 * Tradução dos OIDs de digest/cifra de um SignerInfo para nomes legíveis.
 */
public final class AlgoritmoNomes {

	private AlgoritmoNomes() {
	}

	public static String descrever(String digestOid, String encryptionOid) {
		String digest = digestNome(digestOid);
		String cifra = cifraNome(encryptionOid);
		if (digest == null && cifra == null) {
			return "CMS";
		}
		if (digest == null) {
			return cifra;
		}
		if (cifra == null) {
			return digest;
		}
		return digest + "with" + cifra;
	}

	private static String digestNome(String oid) {
		if (oid == null) {
			return null;
		}
		return switch (oid) {
			case "1.3.14.3.2.26" -> "SHA1";
			case "2.16.840.1.101.3.4.2.4" -> "SHA224";
			case "2.16.840.1.101.3.4.2.1" -> "SHA256";
			case "2.16.840.1.101.3.4.2.2" -> "SHA384";
			case "2.16.840.1.101.3.4.2.3" -> "SHA512";
			case "2.16.840.1.101.3.4.2.5" -> "SHA512/224";
			case "2.16.840.1.101.3.4.2.6" -> "SHA512/256";
			case "1.2.840.113549.2.5" -> "MD5";
			default -> null;
		};
	}

	private static String cifraNome(String oid) {
		if (oid == null) {
			return null;
		}
		return switch (oid) {
			case "1.2.840.113549.1.1.1", "1.2.840.113549.1.1.5", "1.2.840.113549.1.1.11",
					"1.2.840.113549.1.1.12", "1.2.840.113549.1.1.13", "1.2.840.113549.1.1.14" -> "RSA";
			case "1.2.840.10045.2.1", "1.2.840.10045.4.1", "1.2.840.10045.4.3.2", "1.2.840.10045.4.3.3",
					"1.2.840.10045.4.3.4" -> "ECDSA";
			case "1.2.840.10040.4.1", "1.2.840.10040.4.3" -> "DSA";
			default -> null;
		};
	}
}
