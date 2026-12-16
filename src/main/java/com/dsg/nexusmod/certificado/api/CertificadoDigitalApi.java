package com.dsg.nexusmod.certificado.api;

import java.util.List;

/**
 * Contrato público do plugin para outros plugins: assinatura, validação e
 * consulta de certificados registrados. Não expõe KeyStore, PrivateKey, PIN ou
 * classes do BouncyCastle.
 */
public interface CertificadoDigitalApi {

	ResultadoAssinatura assinar(byte[] conteudo, OpcoesAssinatura opcoes, ProvedorCredenciais credenciais);

	ResultadoValidacao validar(byte[] conteudo, byte[] assinatura, TipoAssinatura tipo);

	List<CertificadoRegistrado> listarCertificadosRegistrados();
}
