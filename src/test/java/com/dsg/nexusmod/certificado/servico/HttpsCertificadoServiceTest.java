package com.dsg.nexusmod.certificado.servico;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.certificado.support.CertificadoTestFactory;
import com.dsg.nexusmod.certificado.support.CertificadoTestFactory.CertificadoGerado;

class HttpsCertificadoServiceTest {

	@TempDir
	Path tempDir;

	@Test
	void deveGerarAutoassinadoECriarSslContext() throws Exception {
		HttpsCertificadoService service = new HttpsCertificadoService(tempDir.resolve("https"));
		assertNull(service.infoAtual());

		assertNotNull(service.criarSslContext());

		HttpsCertificadoInfo info = service.infoAtual();
		assertNotNull(info);
		assertTrue(info.valido());
		assertTrue(info.diasRestantes() > 300);
		assertTrue(info.subject().contains("NexusMod"));
		assertTrue(info.sans().stream().anyMatch(s -> s.contains("localhost")));
		assertTrue(info.sans().stream().anyMatch(s -> s.contains("127.0.0.1")));
		assertTrue(info.fingerprintSha256().matches("([0-9A-F]{2}:){31}[0-9A-F]{2}"),
				() -> "fingerprint inesperado: " + info.fingerprintSha256());
		assertTrue(Files.isRegularFile(service.getKeystore()));
		assertTrue(Files.isRegularFile(tempDir.resolve("https").resolve("keystore.pass")));
	}

	@Test
	void deveImportarKeystoreEExportarCertificadoPublico() throws Exception {
		HttpsCertificadoService service = new HttpsCertificadoService(tempDir.resolve("https"));
		CertificadoGerado gerado = CertificadoTestFactory.gerarCertificadoValido("HTTPS IMPORTADO", null);
		Path arquivo = CertificadoTestFactory.gravarKeystore(tempDir.resolve("origem.p12"), "PKCS12",
				gerado, CertificadoTestFactory.SENHA);

		HttpsCertificadoInfo info = service.importar(arquivo, CertificadoTestFactory.SENHA);
		assertTrue(info.subject().contains("HTTPS IMPORTADO"));
		assertNotNull(service.criarSslContext());
		assertTrue(service.certificadoPublicoPem().contains("BEGIN CERTIFICATE"));

		assertThrows(ServicoRestException.class,
				() -> service.importar(arquivo, "senha-errada".toCharArray()));
	}

	@Test
	void deveRecusarArquivoSemChavePrivada() throws Exception {
		HttpsCertificadoService service = new HttpsCertificadoService(tempDir.resolve("https"));
		CertificadoGerado gerado = CertificadoTestFactory.gerarCertificadoValido("SEM CHAVE", null);
		Path trust = CertificadoTestFactory.gravarTruststore(tempDir.resolve("cert.p12"), "PKCS12",
				gerado.certificate(), CertificadoTestFactory.SENHA);
		ServicoRestException erro = assertThrows(ServicoRestException.class,
				() -> service.importar(trust, CertificadoTestFactory.SENHA));
		assertEquals(400, erro.status());
		assertFalse(Files.exists(service.getKeystore()));
	}
}
