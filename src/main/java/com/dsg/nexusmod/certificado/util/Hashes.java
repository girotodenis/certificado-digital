package com.dsg.nexusmod.certificado.util;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;

import com.dsg.nexusmod.certificado.api.ArquivoInfo;
import com.dsg.nexusmod.certificado.certificado.CertificadoException;

/**
 * Cálculo de hashes e montagem de metadados de arquivo.
 */
public final class Hashes {

	private Hashes() {
	}

	public static String sha256Hex(byte[] bytes) {
		return hex("SHA-256", bytes);
	}

	public static String sha512Hex(byte[] bytes) {
		return hex("SHA-512", bytes);
	}

	private static String hex(String algorithm, byte[] bytes) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance(algorithm).digest(bytes));
		} catch (NoSuchAlgorithmException e) {
			throw new CertificadoException("Algoritmo " + algorithm + " indisponível.", e);
		}
	}

	public static ArquivoInfo arquivoInfo(byte[] bytes, String nome, Instant modificadoEm) {
		byte[] dados = bytes == null ? new byte[0] : bytes;
		String nomeFinal = nome == null || nome.isBlank() ? "conteudo.bin" : nome;
		return new ArquivoInfo(
				nomeFinal,
				dados.length,
				sha256Hex(dados),
				sha512Hex(dados),
				iso(modificadoEm));
	}

	public static String iso(Instant instant) {
		return instant == null ? null : instant.truncatedTo(ChronoUnit.SECONDS).toString();
	}
}
