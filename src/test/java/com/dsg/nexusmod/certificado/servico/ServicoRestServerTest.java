package com.dsg.nexusmod.certificado.servico;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.Base64;
import java.util.List;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.certificado.CertificadoContext;
import com.dsg.nexusmod.certificado.api.OpcoesAssinatura;
import com.dsg.nexusmod.certificado.api.ResultadoAssinatura;
import com.dsg.nexusmod.certificado.api.TipoAssinatura;
import com.dsg.nexusmod.certificado.certificado.CertificadoListado;
import com.dsg.nexusmod.certificado.certificado.SelecaoCertificado;
import com.dsg.nexusmod.certificado.driver.A1Registro;
import com.dsg.nexusmod.certificado.settings.CertificadoSettings;
import com.dsg.nexusmod.certificado.support.CertificadoTestFactory;
import com.dsg.nexusmod.certificado.support.CertificadoTestFactory.CertificadoGerado;
import com.dsg.nexusmod.certificado.support.TestPluginServices;

class ServicoRestServerTest {

	private static final String MB = "----TestBoundary123";

	@TempDir
	Path tempDir;

	private HttpClient client;

	@Test
	void deveIniciarServirHealthEStatusEPararNoDescarte() throws Exception {
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			configurarBase(services);
			CertificadoContext context = CertificadoContext.criar(services);
			try {
				context.servicoRest().iniciar();
				ServicoRestStatus status = context.servicoRest().status();
				assertTrue(status.rodando());
				assertEquals("EXECUTANDO", status.estado());
				assertTrue(status.portaEfetiva() > 0);
				assertTrue(status.uptimeMs() >= 0);
				assertNotNull(status.certificadoHttps());
				assertTrue(status.certificadoHttps().valido());
				assertNotNull(status.memoria());
				String base = baseUrl(status);
				int porta = status.portaEfetiva();

				HttpResponse<String> health = get(base + "/api/health");
				assertEquals(200, health.statusCode(), health.body());
				assertTrue(health.body().contains("\"status\": \"UP\""), health.body());
				assertTrue(health.body().contains("uptimeMs"));

				HttpResponse<String> servico = get(base + "/api/servico");
				assertEquals(200, servico.statusCode(), servico.body());
				assertTrue(servico.body().contains("\"rodando\": true"), servico.body());
				assertTrue(servico.body().contains("certificadoHttps"), servico.body());
				assertTrue(servico.body().contains("estatisticas"), servico.body());
				assertTrue(servico.body().contains("memoria"), servico.body());

				context.servicoRest().reiniciar();
				assertTrue(context.servicoRest().isRodando());
				int porta2 = context.servicoRest().status().portaEfetiva();
				assertTrue(porta2 > 0);

				context.servicoRest().parar();
				assertFalse(context.servicoRest().isRodando());
				assertEquals("PARADO", context.servicoRest().status().estado());
				portaLivre(porta);
				portaLivre(porta2);
			} finally {
				context.close();
			}
			assertFalse(context.servicoRest().isRodando());
			assertTrue(context.servicoRest().isFechado());
		}
	}

	@Test
	void deveExigirTokenEAplicarCors() throws Exception {
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			configurarBase(services);
			definir(services, CertificadoSettings.KEY_SERVICO_TOKEN, "segredo-teste");
			definir(services, CertificadoSettings.KEY_SERVICO_ORIGENS, "https://app.example.com");
			CertificadoContext context = CertificadoContext.criar(services);
			try {
				context.servicoRest().iniciar();
				String base = baseUrl(context.servicoRest().status());

				assertEquals(200, get(base + "/api/health").statusCode());

				HttpResponse<String> semToken = get(base + "/api/servico");
				assertEquals(401, semToken.statusCode(), semToken.body());
				assertTrue(semToken.body().contains("NAO_AUTORIZADO"));

				HttpResponse<String> comHeader = get(base + "/api/servico", "X-API-Key", "segredo-teste");
				assertEquals(200, comHeader.statusCode(), comHeader.body());

				HttpResponse<String> bearer = get(base + "/api/servico", "Authorization", "Bearer segredo-teste");
				assertEquals(200, bearer.statusCode(), bearer.body());

				HttpResponse<String> origemPermitida = get(base + "/api/servico",
						"X-API-Key", "segredo-teste", "Origin", "https://app.example.com");
				assertEquals(200, origemPermitida.statusCode(), origemPermitida.body());
				assertEquals("https://app.example.com",
						origemPermitida.headers().firstValue("Access-Control-Allow-Origin").orElse(""));

				HttpResponse<String> origemNegada = get(base + "/api/servico",
						"X-API-Key", "segredo-teste", "Origin", "https://evil.example.com");
				assertEquals(403, origemNegada.statusCode(), origemNegada.body());

				HttpResponse<String> preflight = send(
						HttpRequest.newBuilder(URI.create(base + "/api/servico"))
								.method("OPTIONS", HttpRequest.BodyPublishers.noBody())
								.header("Origin", "https://app.example.com")
								.build(),
						HttpResponse.BodyHandlers.ofString());
				assertEquals(204, preflight.statusCode());
				assertEquals("https://app.example.com",
						preflight.headers().firstValue("Access-Control-Allow-Origin").orElse(""));
			} finally {
				context.close();
			}
		}
	}

	@Test
	void deveAssinarValidarEBloquearSemSessao() throws Exception {
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			configurarBase(services);
			CertificadoContext context = CertificadoContext.criar(services);
			try {
				CertificadoGerado gerado = CertificadoTestFactory.gerarCertificadoValido("REST TITULAR",
						"12345678901");
				Path pfx = CertificadoTestFactory.gravarKeystore(tempDir.resolve("rest.p12"), "PKCS12",
						gerado, CertificadoTestFactory.SENHA);
				A1Registro registro = context.a1Service().importar(pfx, "Certificado REST");
				String id = "a1:" + registro.id();
				context.servicoRest().iniciar();
				String base = baseUrl(context.servicoRest().status());
				byte[] conteudo = "conteudo para assinar via REST".getBytes(StandardCharsets.UTF_8);
				String urlAssinar = base + "/api/assinaturas/documento?certificadoId="
						+ URLEncoder.encode(id, StandardCharsets.UTF_8) + "&nomeArquivo=doc.pdf";

				HttpResponse<String> bloqueado = post(urlAssinar, conteudo, "application/octet-stream");
				assertEquals(409, bloqueado.statusCode(), bloqueado.body());
				assertTrue(bloqueado.body().contains("CERTIFICADO_BLOQUEADO"), bloqueado.body());

				desbloquear(context, registro);

				HttpResponse<String> json = post(urlAssinar, conteudo, "application/octet-stream");
				assertEquals(200, json.statusCode(), json.body());
				assertTrue(json.body().contains("\"ok\": true"), json.body());
				assertTrue(json.body().contains("\"base64\""), json.body());
				assertTrue(json.body().contains("\"tipo\": \"ATTACHED\""), json.body());
				assertTrue(json.body().contains("\"tipo\": \"DETACHED\""), json.body());

				HttpResponse<byte[]> p7m = postBytes(urlAssinar + "&formato=p7m", conteudo,
						"application/octet-stream");
				assertEquals(200, p7m.statusCode());
				assertTrue(p7m.headers().firstValue("Content-Type").orElse("")
						.startsWith("application/pkcs7-mime"));
				assertTrue(context.api().validar(null, p7m.body(), TipoAssinatura.ATTACHED).valido());

				HttpResponse<String> validacao = post(base + "/api/assinaturas/validacao", p7m.body(),
						"application/octet-stream");
				assertEquals(200, validacao.statusCode(), validacao.body());
				assertTrue(validacao.body().contains("\"valido\": true"), validacao.body());

				byte[] multipart = multipartComArquivo("arquivo", "multipart.pdf", conteudo,
						"certificadoId", id);
				HttpResponse<String> respostaMultipart = post(base + "/api/assinaturas/documento", multipart,
						"multipart/form-data; boundary=" + MB);
				assertEquals(200, respostaMultipart.statusCode(), respostaMultipart.body());
				assertTrue(respostaMultipart.body().contains("\"ok\": true"), respostaMultipart.body());

				// assinatura destacada via API para validar multipart DETACHED
				ResultadoAssinatura direta = context.api().assinar(conteudo,
						OpcoesAssinatura.builder(id).nomeArquivo("doc.pdf").build(),
						solicitacao -> CertificadoTestFactory.SENHA.clone());
				assertTrue(direta.ok(), () -> "erros: " + direta.erros());
				byte[] p7s = Base64.getDecoder().decode(direta.assinaturas().stream()
						.filter(a -> "DETACHED".equals(a.tipo())).findFirst().orElseThrow().base64());
				byte[] multipartValidacao = multipartValidacaoDestacada(conteudo, p7s);
				HttpResponse<String> validacaoDestacada = post(base + "/api/assinaturas/validacao",
						multipartValidacao, "multipart/form-data; boundary=" + MB);
				assertEquals(200, validacaoDestacada.statusCode(), validacaoDestacada.body());
				assertTrue(validacaoDestacada.body().contains("\"valido\": true"),
						validacaoDestacada.body());
				assertTrue(validacaoDestacada.body().contains("\"tipo\": \"DETACHED\""),
						validacaoDestacada.body());

				// limite de corpo (alterações valem após reiniciar o serviço)
				definir(services, CertificadoSettings.KEY_SERVICO_MAX_UPLOAD_MB, "1");
				context.servicoRest().reiniciar();
				String base2 = baseUrl(context.servicoRest().status());
				String urlAssinar2 = base2 + "/api/assinaturas/documento?certificadoId="
						+ URLEncoder.encode(id, StandardCharsets.UTF_8) + "&nomeArquivo=doc.pdf";
				byte[] grande = new byte[1024 * 1024 + 1];
				HttpResponse<String> excedido = post(urlAssinar2, grande, "application/octet-stream");
				assertEquals(413, excedido.statusCode(), excedido.body());
				assertTrue(excedido.body().contains("CORPO_MUITO_GRANDE"), excedido.body());

				// credencial opcional na requisição HTTPS
				definir(services, CertificadoSettings.KEY_SERVICO_MAX_UPLOAD_MB, "50");
				definir(services, CertificadoSettings.KEY_SERVICO_CREDENCIAL_REQUISICAO, "true");
				context.servicoRest().reiniciar();
				String base3 = baseUrl(context.servicoRest().status());
				String urlAssinar3 = base3 + "/api/assinaturas/documento?certificadoId="
						+ URLEncoder.encode(id, StandardCharsets.UTF_8) + "&nomeArquivo=doc.pdf";
				context.sessaoCertificado().limparSessao();
				HttpResponse<String> semCredencial = post(urlAssinar3, conteudo, "application/octet-stream");
				assertEquals(409, semCredencial.statusCode(), semCredencial.body());
				HttpResponse<String> comCredencial = post(urlAssinar3, conteudo, "application/octet-stream",
						"X-Certificado-Credencial", new String(CertificadoTestFactory.SENHA));
				assertEquals(200, comCredencial.statusCode(), comCredencial.body());
				assertTrue(comCredencial.body().contains("\"ok\": true"), comCredencial.body());
			} finally {
				context.close();
			}
		}
	}

	@Test
	void deveIniciarAutomaticamenteEFalharComPortaOcupada() throws Exception {
		try (TestPluginServices services = new TestPluginServices(tempDir)) {
			configurarBase(services);
			definir(services, CertificadoSettings.KEY_SERVICO_HABILITADO, "true");
			CertificadoContext context = CertificadoContext.criar(services);
			try {
				long limite = System.currentTimeMillis() + 10_000;
				while (!context.servicoRest().isRodando() && System.currentTimeMillis() < limite) {
					Thread.sleep(50);
				}
				assertTrue(context.servicoRest().isRodando());
				int porta = context.servicoRest().status().portaEfetiva();

				try (TestPluginServices services2 = new TestPluginServices(tempDir.resolve("outro"))) {
					definir(services2, CertificadoSettings.KEY_SERVICO_HOST, "127.0.0.1");
					definir(services2, CertificadoSettings.KEY_SERVICO_PORTA, String.valueOf(porta));
					CertificadoContext context2 = CertificadoContext.criar(services2);
					try {
						ServicoRestException erro = assertThrows(ServicoRestException.class,
								() -> context2.servicoRest().iniciar());
						assertEquals(500, erro.status());
						assertEquals("FALHA_INICIO", erro.codigo());
						assertFalse(context2.servicoRest().isRodando());
						assertEquals("ERRO", context2.servicoRest().status().estado());
						assertNotNull(context2.servicoRest().status().erro());
					} finally {
						context2.close();
					}
				}
			} finally {
				context.close();
			}
			assertFalse(context.servicoRest().isRodando());
		}
	}

	private void configurarBase(TestPluginServices services) {
		definir(services, CertificadoSettings.KEY_SERVICO_HOST, "127.0.0.1");
		definir(services, CertificadoSettings.KEY_SERVICO_PORTA, "0");
		definir(services, CertificadoSettings.KEY_SERVICO_HTTPS, "true");
		definir(services, CertificadoSettings.KEY_SERVICO_HABILITADO, "false");
	}

	private static void definir(TestPluginServices services, String key, String value) {
		services.settingsConcrete().set(CertificadoSettings.NAMESPACE, key, value);
	}

	private static void desbloquear(CertificadoContext context, A1Registro registro) {
		char[] senhaListar = CertificadoTestFactory.SENHA.clone();
		List<CertificadoListado> lista = context.certificadoManager().listarA1(registro, senhaListar);
		CertificadoListado escolhido = lista.get(0);
		SelecaoCertificado selecao = SelecaoCertificado.a1(registro, escolhido.alias(), escolhido.info());
		context.sessaoCertificado().ativarSelecaoAutenticada(selecao, CertificadoTestFactory.SENHA.clone());
	}

	private static String baseUrl(ServicoRestStatus status) {
		return "https://127.0.0.1:" + status.portaEfetiva();
	}

	private static void portaLivre(int porta) throws Exception {
		try (ServerSocket socket = new ServerSocket()) {
			socket.bind(new InetSocketAddress("127.0.0.1", porta));
		}
	}

	private HttpClient client() throws Exception {
		if (client == null) {
			SSLContext ssl = SSLContext.getInstance("TLS");
			ssl.init(null, new TrustManager[] { new X509TrustManager() {
				@Override
				public void checkClientTrusted(X509Certificate[] chain, String authType) {
				}

				@Override
				public void checkServerTrusted(X509Certificate[] chain, String authType) {
				}

				@Override
				public X509Certificate[] getAcceptedIssuers() {
					return new X509Certificate[0];
				}
			} }, new SecureRandom());
			client = HttpClient.newBuilder().sslContext(ssl).connectTimeout(Duration.ofSeconds(5)).build();
		}
		return client;
	}

	private HttpResponse<String> get(String url, String... headers) throws Exception {
		HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15)).GET();
		aplicarHeaders(builder, headers);
		return send(builder.build(), HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> post(String url, byte[] body, String contentType, String... headers)
			throws Exception {
		HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
				.POST(HttpRequest.BodyPublishers.ofByteArray(body))
				.header("Content-Type", contentType);
		aplicarHeaders(builder, headers);
		return send(builder.build(), HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<byte[]> postBytes(String url, byte[] body, String contentType, String... headers)
			throws Exception {
		HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
				.POST(HttpRequest.BodyPublishers.ofByteArray(body))
				.header("Content-Type", contentType);
		aplicarHeaders(builder, headers);
		return send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
	}

	private static void aplicarHeaders(HttpRequest.Builder builder, String... headers) {
		for (int i = 0; i + 1 < headers.length; i += 2) {
			builder.header(headers[i], headers[i + 1]);
		}
	}

	private <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> handler) throws Exception {
		return client().send(request, handler);
	}

	private static byte[] multipartComArquivo(String campo, String nomeArquivo, byte[] conteudo,
			String campoTexto, String valorTexto) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		escrever(out, "--" + MB + "\r\n");
		escrever(out, "Content-Disposition: form-data; name=\"" + campoTexto + "\"\r\n\r\n" + valorTexto + "\r\n");
		escrever(out, "--" + MB + "\r\n");
		escrever(out, "Content-Disposition: form-data; name=\"" + campo + "\"; filename=\"" + nomeArquivo
				+ "\"\r\n");
		escrever(out, "Content-Type: application/octet-stream\r\n\r\n");
		out.writeBytes(conteudo);
		escrever(out, "\r\n--" + MB + "--\r\n");
		return out.toByteArray();
	}

	private static byte[] multipartValidacaoDestacada(byte[] conteudo, byte[] assinatura) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		escrever(out, "--" + MB + "\r\n");
		escrever(out, "Content-Disposition: form-data; name=\"tipo\"\r\n\r\nDETACHED\r\n");
		escrever(out, "--" + MB + "\r\n");
		escrever(out, "Content-Disposition: form-data; name=\"conteudo\"; filename=\"doc.pdf\"\r\n");
		escrever(out, "Content-Type: application/octet-stream\r\n\r\n");
		out.writeBytes(conteudo);
		escrever(out, "\r\n--" + MB + "\r\n");
		escrever(out, "Content-Disposition: form-data; name=\"assinatura\"; filename=\"doc.pdf.p7s\"\r\n");
		escrever(out, "Content-Type: application/octet-stream\r\n\r\n");
		out.writeBytes(assinatura);
		escrever(out, "\r\n--" + MB + "--\r\n");
		return out.toByteArray();
	}

	private static void escrever(ByteArrayOutputStream out, String texto) {
		out.writeBytes(texto.getBytes(StandardCharsets.UTF_8));
	}
}
