package com.dsg.nexusmod.certificado.certificado;

import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;

/**
 * Contrato comum para os repositórios de certificados A1, A3 (PKCS#11) e
 * Windows-MY.
 */
public interface TipoKeyStore extends AutoCloseable {

	/**
	 * Carrega o keystore usando a credencial informada. O array de caracteres
	 * não deve ser mantido pelo chamador após a chamada; implementações podem
	 * guardar uma cópia temporária apenas para recuperar a chave privada e
	 * limpá-la em {@link #close()}.
	 *
	 * @param senha senha do keystore A1 ou PIN do token A3
	 */
	void load(char[] senha);

	KeyStore getKeyStore();

	X509Certificate getCertificate(String alias);

	PrivateKey getPrivateKey(String alias);

	default Certificate[] getCertificateChain(String alias) {
		KeyStore keyStore = getKeyStore();
		if (keyStore == null || alias == null) {
			return new Certificate[0];
		}
		try {
			Certificate[] chain = keyStore.getCertificateChain(alias);
			if (chain != null && chain.length > 0) {
				return chain;
			}
			X509Certificate certificate = getCertificate(alias);
			return certificate == null ? new Certificate[0] : new Certificate[] { certificate };
		} catch (KeyStoreException e) {
			throw new CertificadoException("Não foi possível obter a cadeia de certificados.", e);
		}
	}

	@Override
	default void close() {
	}
}
