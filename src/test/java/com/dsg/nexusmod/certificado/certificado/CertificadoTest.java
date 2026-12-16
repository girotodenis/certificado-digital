package com.dsg.nexusmod.certificado.certificado;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.certificado.support.CertificadoTestFactory;
import com.dsg.nexusmod.certificado.support.CertificadoTestFactory.CertificadoGerado;

class CertificadoTest {

	@TempDir
	Path tempDir;

	@Test
	void deveLerMetadadosDoCertificadoA1() throws Exception {
		CertificadoGerado gerado = CertificadoTestFactory.gerarCertificadoValido("TITULAR TESTE", "12345678901");
		Path arquivo = CertificadoTestFactory.gravarKeystore(tempDir.resolve("a1.p12"), "PKCS12", gerado,
				CertificadoTestFactory.SENHA);

		try (A1KeyStore keyStore = new A1KeyStore(arquivo, "PKCS12")) {
			keyStore.load(CertificadoTestFactory.SENHA);
			List<Certificado> certificados = new CertificadoService().certificados(keyStore);
			assertEquals(1, certificados.size());
			Certificado certificado = certificados.get(0);
			assertEquals("TITULAR TESTE", certificado.emitidoPara());
			assertEquals("TITULAR TESTE", certificado.emitidoPor());
			assertTrue(certificado.isValido());
			assertNotNull(certificado.validoDe());
			assertNotNull(certificado.validoAte());
			assertNotNull(certificado.serial());
			assertNotNull(certificado.getPrivateKey());
			assertEquals("PF", certificado.pessoaInfo().getTipoPessoa());
			assertEquals("12345678901", certificado.pessoaInfo().getCpf());
			assertTrue(certificado.toPEMString().contains("BEGIN CERTIFICATE"));
			assertNotNull(certificado.getCadeiaCertificado());
		}
	}

	@Test
	void certificadoVencidoNaoEValido() throws Exception {
		CertificadoGerado gerado = CertificadoTestFactory.gerarCertificadoVencido("VENCIDO", null);
		Path arquivo = CertificadoTestFactory.gravarKeystore(tempDir.resolve("vencido.jks"), "JKS", gerado,
				CertificadoTestFactory.SENHA);

		try (A1KeyStore keyStore = new A1KeyStore(arquivo, "JKS")) {
			keyStore.load(CertificadoTestFactory.SENHA);
			Certificado certificado = new CertificadoService().certificados(keyStore).get(0);
			assertFalse(certificado.isValido());
			assertEquals("VENCIDO", certificado.emitidoPara());
		}
	}

	@Test
	void deveDetectarTipoDoArquivo() throws Exception {
		CertificadoGerado gerado = CertificadoTestFactory.gerarCertificadoValido("TIPO", null);
		Path p12 = CertificadoTestFactory.gravarKeystore(tempDir.resolve("tipo.p12"), "PKCS12", gerado,
				CertificadoTestFactory.SENHA);
		Path jks = CertificadoTestFactory.gravarKeystore(tempDir.resolve("tipo.jks"), "JKS", gerado,
				CertificadoTestFactory.SENHA);
		assertEquals(A1KeyStore.TIPO_PKCS12, A1KeyStore.detectarTipo(p12));
		assertEquals(A1KeyStore.TIPO_JKS, A1KeyStore.detectarTipo(jks));
	}
}
