package com.dsg.nexusmod.certificado.api;

/**
 * Tipo de assinatura CMS/PKCS#7.
 */
public enum TipoAssinatura {
	/** CMS com conteúdo encapsulado (.p7m). */
	ATTACHED,
	/** CMS sem conteúdo (.p7s), exigindo o arquivo original na validação. */
	DETACHED
}
