package com.dsg.nexusmod.certificado.assinatura;

import com.dsg.nexusmod.certificado.api.TipoAssinatura;

/**
 * Bytes da assinatura CMS gerada para uso interno/gravação em arquivo.
 */
public record AssinaturaGeradaBytes(TipoAssinatura tipo, byte[] bytes) {
}
