package com.dsg.nexusmod.certificado.certificado;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.certificado.CertificadoContext;
import com.dsg.nexusmod.certificado.driver.A1Registro;
import com.dsg.nexusmod.certificado.support.CertificadoTestFactory;
import com.dsg.nexusmod.certificado.support.CertificadoTestFactory.CertificadoGerado;
import com.dsg.nexusmod.certificado.support.TestPluginServices;

class A1ServiceTest {

	@TempDir
	Path tempDir;

	@Test
	void deveImportarListarSelecionarERemoverVariosA1() throws Exception {
		Path p12 = criarArquivo("primeiro", "primeiro.p12", "PKCS12");
		Path jks = criarArquivo("segundo", "segundo.jks", "JKS");

		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoContext context = CertificadoContext.criar(services);
			try {
				A1Service a1 = context.a1Service();
				A1Registro primeiro = a1.importar(p12, "Certificado Um");
				A1Registro segundo = a1.importar(jks, "Certificado Dois");

				assertTrue(primeiro.id() > 0);
				assertEquals("Certificado Um", primeiro.nome());
				assertEquals("PKCS12", primeiro.tipo());
				assertEquals(64, primeiro.sha256().length());
				assertEquals("JKS", segundo.tipo());
				assertEquals(2, a1.listar().size());

				Path arquivoGerenciado = a1.resolverArquivo(primeiro);
				assertTrue(Files.isRegularFile(arquivoGerenciado));
				assertTrue(arquivoGerenciado.normalize().startsWith(context.getA1Dir().normalize()));
				assertFalse(arquivoGerenciado.getFileName().toString().equals(p12.getFileName().toString()));

				CertificadoException duplicado = assertThrows(CertificadoException.class,
						() -> a1.importar(p12, "Duplicado"));
				assertTrue(duplicado.getMessage().contains("já foi importado"));

				a1.remover(primeiro.id());
				assertFalse(Files.exists(arquivoGerenciado));
				assertEquals(1, a1.listar().size());
				assertEquals(segundo.id(), a1.listar().get(0).id());
			} finally {
				context.close();
			}
		}
	}

	@Test
	void naoDevePersistirSenhaNoBanco() throws Exception {
		Path p12 = criarArquivo("senha", "senha.p12", "PKCS12");
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			CertificadoContext context = CertificadoContext.criar(services);
			try {
				context.a1Service().importar(p12, "Com senha");
				List<String> linhas = services.unitOfWorkConcrete()
						.queryRows("SELECT nome, arquivo, tipo, sha256, criado_em FROM certificado_a1",
								row -> row.string("nome") + "|" + row.string("arquivo") + "|"
										+ row.string("tipo") + "|" + row.string("sha256") + "|"
										+ row.string("criado_em"));
				assertEquals(1, linhas.size());
				assertFalse(linhas.get(0).contains("senha-teste"));
			} finally {
				context.close();
			}
		}
	}

	private Path criarArquivo(String cn, String nomeArquivo, String tipo) throws Exception {
		CertificadoGerado gerado = CertificadoTestFactory.gerarCertificadoValido(cn, null);
		Path arquivo = CertificadoTestFactory.gravarKeystore(tempDir.resolve(nomeArquivo), tipo, gerado,
				CertificadoTestFactory.SENHA);
		assertNotNull(arquivo);
		return arquivo;
	}
}
