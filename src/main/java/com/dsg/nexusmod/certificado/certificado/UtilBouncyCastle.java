package com.dsg.nexusmod.certificado.certificado;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.bouncycastle.asn1.ASN1Encodable;
import org.bouncycastle.asn1.ASN1OctetString;
import org.bouncycastle.asn1.ASN1Primitive;
import org.bouncycastle.asn1.ASN1Sequence;
import org.bouncycastle.asn1.ASN1String;
import org.bouncycastle.asn1.ASN1TaggedObject;

/**
 * Utilitários de leitura de extensões ASN.1 ICP-Brasil.
 */
public final class UtilBouncyCastle {

	private UtilBouncyCastle() {
		throw new IllegalStateException("Classe utilitária");
	}

	/**
	 * Extrai a sequência ASN.1 codificada em um item de
	 * {@code getSubjectAlternativeNames} do tipo 0 (otherName).
	 */
	public static ASN1Sequence extractSequence(List<?> item) {
		if (item == null || item.size() < 2 || !(item.get(1) instanceof byte[] data)) {
			return null;
		}
		return extractSequence(data);
	}

	public static ASN1Sequence extractSequence(byte[] encoded) {
		if (encoded == null || encoded.length == 0) {
			return null;
		}
		try {
			ASN1Primitive primitive = ASN1Primitive.fromByteArray(encoded);
			return primitive instanceof ASN1Sequence sequence ? sequence : null;
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	/**
	 * Converte o valor de um OtherName (segundo elemento da sequência) para
	 * texto, aceitando cadeias e octet strings, explícitas ou implícitas.
	 */
	public static String convertDERtoString(ASN1Sequence sequence) {
		if (sequence == null || sequence.size() < 2) {
			return "";
		}
		ASN1Encodable value = sequence.getObjectAt(1);
		ASN1Primitive primitive = unwrap(value);
		if (primitive instanceof ASN1OctetString octet) {
			return new String(octet.getOctets(), StandardCharsets.UTF_8);
		}
		if (primitive instanceof ASN1String string) {
			return string.getString();
		}
		return primitive == null ? "" : primitive.toString();
	}

	private static ASN1Primitive unwrap(ASN1Encodable value) {
		ASN1Encodable current = value;
		for (int i = 0; i < 6 && current != null; i++) {
			if (current instanceof ASN1TaggedObject tagged) {
				ASN1Primitive next = null;
				try {
					next = tagged.getExplicitBaseObject().toASN1Primitive();
				} catch (RuntimeException ignored) {
					// tenta a forma implícita/base abaixo
				}
				if (next == null) {
					try {
						next = tagged.getBaseObject().toASN1Primitive();
					} catch (RuntimeException ignored) {
						return null;
					}
				}
				if (next instanceof ASN1TaggedObject nextTag) {
					current = nextTag;
					continue;
				}
				return next;
			}
			return current.toASN1Primitive();
		}
		return null;
	}
}
