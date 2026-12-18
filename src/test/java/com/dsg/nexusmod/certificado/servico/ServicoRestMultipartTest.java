package com.dsg.nexusmod.certificado.servico;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class ServicoRestMultipartTest {

	private static final String BOUNDARY = "----NexusModBoundary123";

	@Test
	void deveParsearCamposTextoEArquivoBinario() throws Exception {
		byte[] binario = new byte[] { 0, 1, 2, 3, 10, 13, 45, 45, 127, (byte) 255 };
		ByteArrayOutputStream body = new ByteArrayOutputStream();
		escrever(body, "--" + BOUNDARY + "\r\n");
		escrever(body, "Content-Disposition: form-data; name=\"certificadoId\"\r\n\r\n");
		escrever(body, "a1:3\r\n");
		escrever(body, "--" + BOUNDARY + "\r\n");
		escrever(body, "Content-Disposition: form-data; name=\"arquivo\"; filename=\"doc.pdf\"\r\n");
		escrever(body, "Content-Type: application/pdf\r\n\r\n");
		body.write(binario);
		escrever(body, "\r\n--" + BOUNDARY + "--\r\n");

		ServicoRestMultipart multipart = ServicoRestMultipart.parse(
				"multipart/form-data; boundary=\"" + BOUNDARY + "\"", body.toByteArray());

		assertEquals(2, multipart.partes().size());
		assertEquals("a1:3", new String(multipart.parte("certificadoId").orElseThrow().conteudo(),
				StandardCharsets.UTF_8));
		assertEquals(1, multipart.arquivos().size());
		ServicoRestMultipart.Parte arquivo = multipart.primeiroArquivo().orElseThrow();
		assertEquals("arquivo", arquivo.nome());
		assertEquals("doc.pdf", arquivo.nomeArquivo());
		assertEquals("application/pdf", arquivo.contentType());
		assertArrayEquals(binario, arquivo.conteudo());
	}

	@Test
	void deveRecusarMultipartInvalido() {
		ServicoRestException semBoundary = assertThrows(ServicoRestException.class,
				() -> ServicoRestMultipart.parse("application/json", "{}".getBytes(StandardCharsets.UTF_8)));
		assertEquals(400, semBoundary.status());

		ServicoRestException boundaryAusente = assertThrows(ServicoRestException.class,
				() -> ServicoRestMultipart.parse("multipart/form-data; boundary=XYZ",
						"conteudo".getBytes(StandardCharsets.UTF_8)));
		assertEquals(400, boundaryAusente.status());

		assertTrue(ServicoRestMultipart.ehMultipart("multipart/form-data; boundary=x"));
		assertFalse(ServicoRestMultipart.ehMultipart("application/octet-stream"));
		assertEquals("x", ServicoRestMultipart.extrairBoundary("multipart/form-data; boundary=x"));
	}

	private static void escrever(ByteArrayOutputStream out, String texto) {
		out.writeBytes(texto.getBytes(StandardCharsets.UTF_8));
	}
}
