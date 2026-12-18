package com.dsg.nexusmod.certificado.servico;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.certificado.api.AssinaturaGerada;
import com.dsg.nexusmod.certificado.api.CertificadoInfo;
import com.dsg.nexusmod.certificado.api.CertificadoRegistrado;
import com.dsg.nexusmod.certificado.api.CertificadoDigitalApiImpl;
import com.dsg.nexusmod.certificado.api.OpcoesAssinatura;
import com.dsg.nexusmod.certificado.api.ProvedorCredenciais;
import com.dsg.nexusmod.certificado.api.ResultadoAssinatura;
import com.dsg.nexusmod.certificado.api.ResultadoValidacao;
import com.dsg.nexusmod.certificado.api.TipoAssinatura;
import com.dsg.nexusmod.certificado.assinatura.ResultadoOperacaoAssinatura;
import com.dsg.nexusmod.certificado.assinatura.ValidacaoService;
import com.dsg.nexusmod.certificado.certificado.SelecaoCertificado;
import com.dsg.nexusmod.certificado.certificado.SessaoCertificado;
import com.dsg.nexusmod.certificado.json.JsonWriter;
import com.dsg.nexusmod.certificado.settings.CertificadoSettings;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsParameters;
import com.sun.net.httpserver.HttpsServer;

/**
 * Servidor HTTP(S) embutido do plugin para assinatura/validação de arquivos.
 * Usa o {@code com.sun.net.httpserver} do JDK, sem dependências externas, e
 * expõe operações já suportadas pelo núcleo do plugin.
 */
public class ServicoRestServer {

	private static final Logger log = LoggerFactory.getLogger(ServicoRestServer.class);

	private static final String CONTENT_TYPE_JSON = "application/json; charset=utf-8";
	private static final String VERSAO_FALLBACK = "1.2.0";
	private static final long DRENAGEM_EXTRA_BYTES = 4L * 1024 * 1024;

	private final CertificadoSettings settings;
	private final HttpsCertificadoService httpsCertificado;
	private final CertificadoDigitalApiImpl api;
	private final SessaoCertificado sessao;
	private final ValidacaoService validacao;
	private final ServicoRestStatistics estatisticas = new ServicoRestStatistics();
	private final Object lock = new Object();
	private final ReentrantLock operacoes = new ReentrantLock(true);

	private volatile HttpServer server;
	private volatile ExecutorService executor;
	private volatile ServicoRestConfig config;
	private volatile Instant iniciadoEm;
	private volatile String ultimoErro;
	private volatile int portaEfetiva;
	private volatile boolean fechado;

	public ServicoRestServer(CertificadoSettings settings, HttpsCertificadoService httpsCertificado,
			CertificadoDigitalApiImpl api, SessaoCertificado sessao, ValidacaoService validacao) {
		this.settings = settings;
		this.httpsCertificado = httpsCertificado;
		this.api = api;
		this.sessao = sessao;
		this.validacao = validacao;
	}

	public void iniciar() {
		synchronized (lock) {
			if (fechado) {
				throw new ServicoRestException(500, "SERVICO_FECHADO", "O serviço REST foi descartado.");
			}
			if (server != null) {
				return;
			}
			ServicoRestConfig cfg = ServicoRestConfig.from(settings);
			HttpServer criado = null;
			ExecutorService exec = null;
			ultimoErro = null;
			try {
				if (cfg.https()) {
					SSLContext ssl = httpsCertificado.criarSslContext();
					HttpsServer https = HttpsServer.create(new InetSocketAddress(cfg.host(), cfg.porta()), 0);
					https.setHttpsConfigurator(new HttpsConfigurator(ssl) {
						@Override
						public void configure(HttpsParameters params) {
							SSLParameters parametros = getSSLContext().getDefaultSSLParameters();
							List<String> protocolos = new ArrayList<>();
							for (String protocolo : parametros.getProtocols()) {
								if ("TLSv1.3".equals(protocolo) || "TLSv1.2".equals(protocolo)) {
									protocolos.add(protocolo);
								}
							}
							if (!protocolos.isEmpty()) {
								parametros.setProtocols(protocolos.toArray(new String[0]));
							}
							params.setSSLParameters(parametros);
						}
					});
					criado = https;
				} else {
					criado = HttpServer.create(new InetSocketAddress(cfg.host(), cfg.porta()), 0);
				}
				exec = Executors.newVirtualThreadPerTaskExecutor();
				criado.setExecutor(exec);
				criado.createContext("/", this::rotear);
				criado.start();
				this.server = criado;
				this.executor = exec;
				this.config = cfg;
				this.iniciadoEm = Instant.now();
				this.portaEfetiva = criado.getAddress().getPort();
				this.ultimoErro = null;
				log.info("Serviço REST iniciado em {} (HTTPS={}, token={})", cfg.url(portaEfetiva), cfg.https(),
						cfg.tokenObrigatorio() ? "obrigatório" : "desativado");
			} catch (ServicoRestException e) {
				encerrarRecursos(criado, exec);
				this.ultimoErro = e.getMessage();
				throw e;
			} catch (Exception e) {
				encerrarRecursos(criado, exec);
				String mensagem = "Não foi possível iniciar o serviço REST em " + cfg.host() + ":" + cfg.porta()
						+ ": " + mensagemRaiz(e);
				this.ultimoErro = mensagem;
				log.error(mensagem);
				throw new ServicoRestException(500, "FALHA_INICIO", mensagem, e);
			}
		}
	}

	public void parar() {
		synchronized (lock) {
			HttpServer atual = this.server;
			ExecutorService exec = this.executor;
			this.server = null;
			this.executor = null;
			this.iniciadoEm = null;
			this.portaEfetiva = 0;
			this.ultimoErro = null;
			if (atual != null) {
				try {
					atual.stop(0);
				} catch (RuntimeException e) {
					log.debug("Falha ao parar servidor REST: {}", e.getMessage());
				}
			}
			if (exec != null) {
				exec.shutdownNow();
				try {
					exec.awaitTermination(2, TimeUnit.SECONDS);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			}
			if (atual != null) {
				log.info("Serviço REST parado.");
			}
		}
	}

	public void reiniciar() {
		synchronized (lock) {
			parar();
			iniciar();
		}
	}

	public void fechar() {
		synchronized (lock) {
			fechado = true;
			parar();
		}
	}

	public void iniciarAssincrono() {
		Thread.ofVirtual().name("certificado-rest-autostart").start(() -> {
			try {
				iniciar();
			} catch (RuntimeException e) {
				log.warn("Serviço REST não iniciou automaticamente: {}", e.getMessage());
			}
		});
	}

	public boolean isRodando() {
		return server != null;
	}

	public boolean isFechado() {
		return fechado;
	}

	public ServicoRestStatistics estatisticas() {
		return estatisticas;
	}

	public List<ServicoRestStatistics.Evento> eventos() {
		return estatisticas.eventos();
	}

	public HttpsCertificadoService httpsCertificado() {
		return httpsCertificado;
	}

	public HttpsCertificadoInfo gerarCertificadoHttps(int validadeDias) {
		synchronized (lock) {
			HttpsCertificadoInfo info = httpsCertificado.gerarAutoassinado(validadeDias);
			if (server != null) {
				reiniciar();
			}
			return info;
		}
	}

	public HttpsCertificadoInfo importarCertificadoHttps(Path arquivo, char[] senha) {
		synchronized (lock) {
			HttpsCertificadoInfo info = httpsCertificado.importar(arquivo, senha);
			if (server != null) {
				reiniciar();
			}
			return info;
		}
	}

	public void aplicarCertificadoHttps() {
		synchronized (lock) {
			if (server != null) {
				reiniciar();
			}
		}
	}

	public String exportarCertificadoHttpsPem() {
		return httpsCertificado.certificadoPublicoPem();
	}

	public ServicoRestStatus status() {
		ServicoRestConfig cfg = configAtual();
		boolean rodando = server != null;
		Instant inicio = iniciadoEm;
		long uptime = rodando && inicio != null
				? Math.max(0, Duration.between(inicio, Instant.now()).toMillis())
				: 0;
		String estado = rodando ? "EXECUTANDO" : (ultimoErro != null && !ultimoErro.isBlank() ? "ERRO" : "PARADO");
		HttpsCertificadoInfo certificado = null;
		try {
			certificado = httpsCertificado.infoAtual();
		} catch (RuntimeException e) {
			log.debug("Não foi possível ler o certificado HTTPS no status: {}", e.getMessage());
		}
		return new ServicoRestStatus(
				estado,
				rodando,
				inicio == null ? null : inicio.truncatedTo(ChronoUnit.SECONDS).toString(),
				uptime,
				cfg == null ? "" : cfg.host(),
				cfg == null ? 0 : cfg.porta(),
				portaEfetiva,
				cfg == null || cfg.https(),
				cfg == null ? "" : cfg.url(portaEfetiva),
				lerVersao(),
				ultimoErro,
				certificado,
				estatisticas.snapshot(),
				ServicoRestMemoria.coletar());
	}

	private ServicoRestConfig configAtual() {
		if (server != null && config != null) {
			return config;
		}
		try {
			return ServicoRestConfig.from(settings);
		} catch (RuntimeException e) {
			return config;
		}
	}

	private void encerrarRecursos(HttpServer criado, ExecutorService exec) {
		if (criado != null) {
			try {
				criado.stop(0);
			} catch (RuntimeException ignored) {
				// servidor não chegou a iniciar
			}
		}
		if (exec != null) {
			exec.shutdownNow();
		}
	}

	private void rotear(HttpExchange exchange) throws IOException {
		long inicio = System.nanoTime();
		estatisticas.requisicaoIniciada();
		String metodo = exchange.getRequestMethod();
		String rota = exchange.getRequestURI().getPath();
		int status = 500;
		try {
			status = despachar(exchange);
		} catch (ServicoRestException e) {
			status = responderErroSeguro(exchange, e.status(), e.codigo(), e.getMessage());
		} catch (Exception e) {
			log.error("Falha ao processar {} {}: {}", metodo, rota, mensagemRaiz(e));
			status = responderErroSeguro(exchange, 500, "ERRO_INTERNO",
					"Falha interna ao processar a requisição.");
		} finally {
			try {
				exchange.close();
			} catch (RuntimeException ignored) {
				// conexão já encerrada
			}
			estatisticas.requisicaoFinalizada(metodo, rota, status, (System.nanoTime() - inicio) / 1_000_000);
		}
	}

	private int despachar(HttpExchange exchange) throws IOException {
		ServicoRestConfig cfg = this.config;
		if (cfg == null) {
			throw new ServicoRestException(503, "SERVICO_INDISPONIVEL",
					"Serviço REST não está em execução.");
		}
		String metodo = exchange.getRequestMethod().toUpperCase(Locale.ROOT);
		String caminho = normalizarCaminho(exchange.getRequestURI().getPath());

		String origem = cabecalho(exchange, "Origin");
		if (origem != null) {
			if (!corsPermitido(cfg, origem)) {
				return responderErro(exchange, 403, "ORIGEM_NAO_PERMITIDA",
						"Origem não permitida pelas configurações de CORS.");
			}
			adicionarCabecalhosCors(exchange, cfg, origem);
		}
		if ("OPTIONS".equals(metodo)) {
			exchange.sendResponseHeaders(204, -1);
			return 204;
		}
		if (!"/api/health".equals(caminho) && cfg.tokenObrigatorio()) {
			String fornecido = tokenFornecido(exchange);
			if (fornecido == null || !comparacaoSegura(cfg.token(), fornecido)) {
				return responderErro(exchange, 401, "NAO_AUTORIZADO",
						"Token de API ausente ou inválido (use o header X-API-Key).");
			}
		}
		Map<String, String> query = query(exchange);
		return switch (metodo + " " + caminho) {
			case "GET /api/health" -> responderHealth(exchange);
			case "GET /api/servico" -> responderJson(exchange, 200, status());
			case "GET /api/certificados" -> responderCertificados(exchange);
			case "GET /api/certificados/atual" -> responderCertificadoAtual(exchange);
			case "POST /api/assinaturas/documento" -> responderAssinarDocumento(exchange, cfg, query);
			case "POST /api/assinaturas/documentos" -> responderAssinarDocumentos(exchange, cfg, query);
			case "POST /api/assinaturas/validacao" -> responderValidacao(exchange, cfg, query);
			default -> responderErro(exchange, 404, "NAO_ENCONTRADO", "Rota não encontrada.");
		};
	}

	private int responderHealth(HttpExchange exchange) throws IOException {
		long uptime = 0;
		Instant inicio = iniciadoEm;
		if (server != null && inicio != null) {
			uptime = Math.max(0, Duration.between(inicio, Instant.now()).toMillis());
		}
		return responderJson(exchange, 200, new HealthJson("UP", uptime, lerVersao()));
	}

	private int responderCertificados(HttpExchange exchange) throws IOException {
		boolean desbloqueado = sessao.estaDesbloqueado();
		SelecaoCertificado selecao = sessao.selecaoAtual().orElse(null);
		SessaoJson sessaoJson = new SessaoJson(desbloqueado,
				selecao == null ? null : selecao.idApi(),
				selecao == null ? null : selecao.alias(),
				selecao == null ? null : selecao.rotulo());
		List<CertificadoRegistrado> registrados = api.listarCertificadosRegistrados();
		return responderJson(exchange, 200, new CertificadosJson(true, registrados, sessaoJson));
	}

	private int responderCertificadoAtual(HttpExchange exchange) throws IOException {
		SelecaoCertificado selecao = sessao.selecaoAtual().orElse(null);
		if (selecao == null) {
			exchange.sendResponseHeaders(204, -1);
			return 204;
		}
		return responderJson(exchange, 200, new CertificadoAtualJson(true, selecao.idApi(), selecao.alias(),
				selecao.rotulo(), selecao.snapshot()));
	}

	private int responderAssinarDocumento(HttpExchange exchange, ServicoRestConfig cfg,
			Map<String, String> query) throws IOException {
		String contentType = cabecalho(exchange, "Content-Type");
		byte[] corpo = lerCorpo(exchange, cfg.maxUploadBytes());
		if (corpo.length == 0) {
			throw new ServicoRestException(400, "CORPO_VAZIO", "Arquivo não informado.");
		}
		Map<String, String> parametros = new LinkedHashMap<>(query);
		byte[] conteudo;
		String nomeArquivo;
		if (ServicoRestMultipart.ehMultipart(contentType)) {
			ServicoRestMultipart multipart = ServicoRestMultipart.parse(contentType, corpo);
			adicionarCamposTexto(multipart, parametros);
			ServicoRestMultipart.Parte arquivo = multipart.primeiroArquivo()
					.orElseThrow(() -> new ServicoRestException(400, "ARQUIVO_NAO_INFORMADO",
							"Nenhum arquivo enviado no multipart."));
			conteudo = arquivo.conteudo();
			nomeArquivo = arquivo.nomeArquivo();
		} else {
			conteudo = corpo;
			nomeArquivo = parametros.get("nomeArquivo");
		}
		if (nomeArquivo == null || nomeArquivo.isBlank()) {
			nomeArquivo = "documento.bin";
		}
		String formato = parametros.get("formato");
		char[] credencial = credencialDaRequisicao(cfg, exchange);
		try {
			OpcoesAssinatura opcoes = construirOpcoes(cfg, exchange, parametros, nomeArquivo);
			ResultadoOperacaoAssinatura operacao = executarAssinatura(cfg, opcoes, conteudo, credencial);
			return responderResultadoAssinatura(exchange, operacao, conteudo, nomeArquivo, formato);
		} finally {
			limpar(credencial);
		}
	}

	private int responderAssinarDocumentos(HttpExchange exchange, ServicoRestConfig cfg,
			Map<String, String> query) throws IOException {
		String contentType = cabecalho(exchange, "Content-Type");
		if (!ServicoRestMultipart.ehMultipart(contentType)) {
			throw new ServicoRestException(415, "CONTENT_TYPE",
					"Use multipart/form-data com múltiplos arquivos para o lote.");
		}
		byte[] corpo = lerCorpo(exchange, cfg.maxUploadBytes());
		ServicoRestMultipart multipart = ServicoRestMultipart.parse(contentType, corpo);
		Map<String, String> parametros = new LinkedHashMap<>(query);
		adicionarCamposTexto(multipart, parametros);
		List<ServicoRestMultipart.Parte> arquivos = multipart.arquivos();
		if (arquivos.isEmpty()) {
			throw new ServicoRestException(400, "ARQUIVO_NAO_INFORMADO",
					"Nenhum arquivo enviado no lote multipart.");
		}
		char[] credencial = credencialDaRequisicao(cfg, exchange);
		try {
			List<ResultadoAssinatura> resultados = new ArrayList<>();
			for (ServicoRestMultipart.Parte parte : arquivos) {
				String nome = parte.nomeArquivo() == null || parte.nomeArquivo().isBlank()
						? "documento.bin"
						: parte.nomeArquivo();
				OpcoesAssinatura opcoes = construirOpcoes(cfg, exchange, parametros, nome);
				ResultadoOperacaoAssinatura operacao = executarAssinatura(cfg, opcoes, parte.conteudo(),
						credencial);
				ResultadoAssinatura resultado = operacao.resultado();
				if (resultado.ok()) {
					estatisticas.assinaturaOk(parte.conteudo().length);
					resultados.add(comBase64(resultado, operacao));
				} else {
					estatisticas.assinaturaErro();
					resultados.add(resultado);
				}
			}
			boolean ok = resultados.stream().allMatch(ResultadoAssinatura::ok);
			return responderJson(exchange, ok ? 200 : 400, new LoteJson(ok, resultados));
		} finally {
			limpar(credencial);
		}
	}

	private int responderResultadoAssinatura(HttpExchange exchange, ResultadoOperacaoAssinatura operacao,
			byte[] conteudo, String nomeArquivo, String formato) throws IOException {
		ResultadoAssinatura resultado = operacao.resultado();
		if (!resultado.ok()) {
			estatisticas.assinaturaErro();
			String mensagem = primeiraMensagem(resultado);
			throw new ServicoRestException(statusErroAssinatura(mensagem), codigoErroAssinatura(mensagem),
					mensagem);
		}
		if (formato != null && !formato.isBlank()) {
			TipoAssinatura tipo = switch (formato.trim().toLowerCase(Locale.ROOT)) {
				case "p7m", "anexada", "attached" -> TipoAssinatura.ATTACHED;
				case "p7s", "destacada", "detached" -> TipoAssinatura.DETACHED;
				default -> throw new ServicoRestException(400, "FORMATO_INVALIDO",
						"Formato inválido: use p7m ou p7s.");
			};
			byte[] bytes = operacao.bytes(tipo).orElseThrow(() -> new ServicoRestException(404,
					"FORMATO_NAO_GERADO", "O formato solicitado não foi gerado nesta assinatura."));
			AssinaturaGerada meta = resultado.assinaturas().stream()
					.filter(item -> tipo.name().equals(item.tipo()))
					.findFirst().orElse(null);
			String nomeSaida = meta != null && meta.arquivo() != null && !meta.arquivo().isBlank()
					? meta.arquivo()
					: nomeArquivo + (tipo == TipoAssinatura.ATTACHED ? ".p7m" : ".p7s");
			String contentType = tipo == TipoAssinatura.ATTACHED
					? "application/pkcs7-mime"
					: "application/pkcs7-signature";
			estatisticas.assinaturaOk(conteudo.length);
			return responderBinario(exchange, 200, contentType, nomeSaida, bytes);
		}
		estatisticas.assinaturaOk(conteudo.length);
		return responderJson(exchange, 200, comBase64(resultado, operacao));
	}

	private int responderValidacao(HttpExchange exchange, ServicoRestConfig cfg,
			Map<String, String> query) throws IOException {
		String contentType = cabecalho(exchange, "Content-Type");
		byte[] corpo = lerCorpo(exchange, cfg.maxUploadBytes());
		if (corpo.length == 0) {
			throw new ServicoRestException(400, "CORPO_VAZIO", "Assinatura não informada.");
		}
		Map<String, String> parametros = new LinkedHashMap<>(query);
		byte[] original = null;
		byte[] assinatura = null;
		String nomeArquivo = parametros.get("nomeArquivo");
		if (ServicoRestMultipart.ehMultipart(contentType)) {
			ServicoRestMultipart multipart = ServicoRestMultipart.parse(contentType, corpo);
			adicionarCamposTexto(multipart, parametros);
			ServicoRestMultipart.Parte parteAssinatura = multipart.parte("assinatura")
					.or(() -> multipart.parte("arquivo"))
					.or(() -> multipart.primeiroArquivo())
					.orElseThrow(() -> new ServicoRestException(400, "ASSINATURA_NAO_INFORMADA",
							"Envie a assinatura no campo \"assinatura\" ou \"arquivo\"."));
			assinatura = parteAssinatura.conteudo();
			if (nomeArquivo == null || nomeArquivo.isBlank()) {
				nomeArquivo = parteAssinatura.nomeArquivo();
			}
			ServicoRestMultipart.Parte parteOriginal = multipart.parte("conteudo")
					.or(() -> multipart.parte("original"))
					.orElse(null);
			if (parteOriginal != null) {
				original = parteOriginal.conteudo();
				if ((nomeArquivo == null || nomeArquivo.isBlank()) && parteOriginal.nomeArquivo() != null) {
					nomeArquivo = parteOriginal.nomeArquivo();
				}
			}
		} else if (contentType != null
				&& contentType.toLowerCase(Locale.ROOT).startsWith("application/octet-stream")) {
			assinatura = corpo;
			if (parametros.get("tipo") == null || parametros.get("tipo").isBlank()) {
				parametros.put("tipo", "ATTACHED");
			}
		} else {
			throw new ServicoRestException(415, "CONTENT_TYPE",
					"Use multipart/form-data ou application/octet-stream para validar.");
		}
		if (assinatura == null || assinatura.length == 0) {
			throw new ServicoRestException(400, "ASSINATURA_NAO_INFORMADA", "Assinatura não informada.");
		}
		TipoAssinatura tipo = parseTipo(parametros.get("tipo"));
		ResultadoValidacao resultado = validacao.validar(original, assinatura, tipo, nomeArquivo);
		if (resultado.valido()) {
			estatisticas.validacaoOk();
		} else {
			estatisticas.validacaoErro();
		}
		return responderJson(exchange, 200, resultado);
	}

	private OpcoesAssinatura construirOpcoes(ServicoRestConfig cfg, HttpExchange exchange,
			Map<String, String> parametros, String nomeArquivo) {
		String certificadoId = primeiroNaoVazio(parametros.get("certificadoId"),
				cabecalho(exchange, "X-Certificado-Id"), cfg.certificadoId());
		if (certificadoId == null || certificadoId.isBlank()) {
			certificadoId = sessao.selecaoAtual().map(SelecaoCertificado::idApi)
					.orElse("");
		}
		if (certificadoId.isBlank()) {
			throw new ServicoRestException(400, "CERTIFICADO_NAO_INFORMADO",
					"Informe o certificado (certificadoId) ou desbloqueie um certificado na sessão do plugin.");
		}
		String alias = primeiroNaoVazio(parametros.get("alias"),
				cabecalho(exchange, "X-Certificado-Alias"),
				cfg.certificadoId().equalsIgnoreCase(certificadoId) ? cfg.certificadoAlias() : null);
		OpcoesAssinatura.Builder builder = OpcoesAssinatura.builder(certificadoId).nomeArquivo(nomeArquivo);
		if (alias != null && !alias.isBlank()) {
			builder.alias(alias.trim());
		}
		Boolean anexada = parseBooleano(parametros.get("gerarAnexada"), "gerarAnexada");
		if (anexada != null) {
			builder.gerarAnexada(anexada);
		}
		Boolean destacada = parseBooleano(parametros.get("gerarDestacada"), "gerarDestacada");
		if (destacada != null) {
			builder.gerarDestacada(destacada);
		}
		String algoritmo = parametros.get("algoritmo");
		if (algoritmo != null && !algoritmo.isBlank()) {
			builder.algoritmo(algoritmo.trim());
		}
		Boolean incluirCadeia = parseBooleano(parametros.get("incluirCadeia"), "incluirCadeia");
		if (incluirCadeia != null) {
			builder.incluirCadeia(incluirCadeia);
		}
		Boolean bloquear = parseBooleano(parametros.get("bloquearCertificadoVencido"),
				"bloquearCertificadoVencido");
		if (bloquear != null) {
			builder.bloquearCertificadoVencido(bloquear);
		}
		return builder.build();
	}

	private ResultadoOperacaoAssinatura executarAssinatura(ServicoRestConfig cfg, OpcoesAssinatura opcoes,
			byte[] conteudo, char[] credencial) {
		boolean adquirido;
		try {
			adquirido = operacoes.tryLock(cfg.timeoutSegundos(), TimeUnit.SECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new ServicoRestException(503, "SERVICO_OCUPADO", "Operação interrompida.");
		}
		if (!adquirido) {
			throw new ServicoRestException(503, "SERVICO_OCUPADO",
					"O serviço está ocupado com outra operação. Tente novamente.");
		}
		try {
			ProvedorCredenciais provedor = credencial == null
					? ProvedorCredenciais.vazio()
					: solicitacao -> credencial.clone();
			return api.assinarComBytes(conteudo, opcoes, provedor);
		} finally {
			operacoes.unlock();
		}
	}

	private char[] credencialDaRequisicao(ServicoRestConfig cfg, HttpExchange exchange) {
		if (!cfg.credencialRequisicao()) {
			return null;
		}
		String valor = cabecalho(exchange, "X-Certificado-Credencial");
		return valor == null || valor.isEmpty() ? null : valor.toCharArray();
	}

	private static ResultadoAssinatura comBase64(ResultadoAssinatura resultado,
			ResultadoOperacaoAssinatura operacao) {
		List<AssinaturaGerada> atualizadas = new ArrayList<>();
		for (AssinaturaGerada item : resultado.assinaturas()) {
			byte[] bytes = null;
			try {
				bytes = operacao.bytes(TipoAssinatura.valueOf(item.tipo())).orElse(null);
			} catch (RuntimeException ignored) {
				// tipo desconhecido: mantém dados originais
			}
			String base64 = bytes != null ? Base64.getEncoder().encodeToString(bytes) : item.base64();
			long tamanho = bytes != null ? bytes.length : item.tamanhoBytes();
			atualizadas.add(new AssinaturaGerada(item.formato(), item.tipo(), item.algoritmo(), item.arquivo(),
					tamanho, item.sha256(), item.incluiCadeia(), base64, item.caminho()));
		}
		return new ResultadoAssinatura(resultado.ok(), resultado.geradoEm(), resultado.arquivo(),
				resultado.certificado(), atualizadas, resultado.erros());
	}

	private static String primeiraMensagem(ResultadoAssinatura resultado) {
		if (resultado != null && resultado.erros() != null && !resultado.erros().isEmpty()) {
			return resultado.erros().get(0);
		}
		return "Falha ao assinar o arquivo.";
	}

	private static String codigoErroAssinatura(String mensagem) {
		String m = mensagem == null ? "" : mensagem.toLowerCase(Locale.ROOT);
		if (m.contains("senha/pin") || m.contains("cancelada") || m.contains("bloqueado")) {
			return "CERTIFICADO_BLOQUEADO";
		}
		if (m.contains("não encontrado") || m.contains("nao encontrado")) {
			return "CERTIFICADO_NAO_ENCONTRADO";
		}
		return "FALHA_ASSINATURA";
	}

	private static int statusErroAssinatura(String mensagem) {
		return switch (codigoErroAssinatura(mensagem)) {
			case "CERTIFICADO_BLOQUEADO" -> 409;
			case "CERTIFICADO_NAO_ENCONTRADO" -> 404;
			default -> 400;
		};
	}

	private static void adicionarCamposTexto(ServicoRestMultipart multipart, Map<String, String> parametros) {
		for (ServicoRestMultipart.Parte parte : multipart.partes()) {
			if (!parte.ehArquivo() && parte.nome() != null) {
				parametros.put(parte.nome(), new String(parte.conteudo(), StandardCharsets.UTF_8).trim());
			}
		}
	}

	private static TipoAssinatura parseTipo(String valor) {
		if (valor == null || valor.isBlank()) {
			return null;
		}
		String normalizado = valor.trim().toLowerCase(Locale.ROOT);
		return switch (normalizado) {
			case "attached", "anexada", "p7m" -> TipoAssinatura.ATTACHED;
			case "detached", "destacada", "p7s" -> TipoAssinatura.DETACHED;
			default -> throw new ServicoRestException(400, "TIPO_INVALIDO",
					"Tipo de assinatura inválido: use ATTACHED ou DETACHED.");
		};
	}

	private static Boolean parseBooleano(String valor, String nome) {
		if (valor == null || valor.isBlank()) {
			return null;
		}
		String normalizado = valor.trim().toLowerCase(Locale.ROOT);
		return switch (normalizado) {
			case "true", "1", "sim", "yes" -> Boolean.TRUE;
			case "false", "0", "nao", "não", "no" -> Boolean.FALSE;
			default -> throw new ServicoRestException(400, "PARAMETRO_INVALIDO",
					"Valor booleano inválido para " + nome + ": " + valor);
		};
	}

	private static String primeiroNaoVazio(String... valores) {
		for (String valor : valores) {
			if (valor != null && !valor.isBlank()) {
				return valor.trim();
			}
		}
		return null;
	}

	private static byte[] lerCorpo(HttpExchange exchange, long limite) throws IOException {
		String tamanhoTexto = cabecalho(exchange, "Content-Length");
		long tamanhoDeclarado = -1;
		if (tamanhoTexto != null && !tamanhoTexto.isBlank()) {
			try {
				tamanhoDeclarado = Long.parseLong(tamanhoTexto.trim());
				if (tamanhoDeclarado < 0) {
					throw new ServicoRestException(400, "CABECALHO_INVALIDO", "Content-Length inválido.");
				}
			} catch (NumberFormatException e) {
				throw new ServicoRestException(400, "CABECALHO_INVALIDO", "Content-Length inválido.");
			}
		}
		if (tamanhoDeclarado > limite) {
			drenarCorpo(exchange, Math.min(tamanhoDeclarado, limite + DRENAGEM_EXTRA_BYTES));
			throw corpoMuitoGrande(limite);
		}
		try (InputStream in = exchange.getRequestBody()) {
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			byte[] buffer = new byte[8192];
			long total = 0;
			int lidos;
			while ((lidos = in.read(buffer)) != -1) {
				total += lidos;
				if (total > limite) {
					drenarCorpo(in, DRENAGEM_EXTRA_BYTES);
					throw corpoMuitoGrande(limite);
				}
				out.write(buffer, 0, lidos);
			}
			return out.toByteArray();
		}
	}

	private static ServicoRestException corpoMuitoGrande(long limite) {
		return new ServicoRestException(413, "CORPO_MUITO_GRANDE",
				"Requisição excede o limite de " + (limite / (1024 * 1024)) + " MB.");
	}

	private static void drenarCorpo(HttpExchange exchange, long maximo) throws IOException {
		try (InputStream in = exchange.getRequestBody()) {
			drenarCorpo(in, maximo);
		}
	}

	private static void drenarCorpo(InputStream in, long maximo) throws IOException {
		byte[] buffer = new byte[8192];
		long total = 0;
		int lidos;
		while (total < maximo && (lidos = in.read(buffer, 0, (int) Math.min(buffer.length, maximo - total))) != -1) {
			total += lidos;
		}
	}

	private static int responderJson(HttpExchange exchange, int status, Object corpo) throws IOException {
		byte[] bytes = JsonWriter.toJson(corpo).getBytes(StandardCharsets.UTF_8);
		Headers headers = exchange.getResponseHeaders();
		headers.set("Content-Type", CONTENT_TYPE_JSON);
		headers.set("Cache-Control", "no-store");
		headers.set("X-Content-Type-Options", "nosniff");
		exchange.sendResponseHeaders(status, bytes.length);
		try (OutputStream out = exchange.getResponseBody()) {
			out.write(bytes);
		}
		return status;
	}

	private static int responderBinario(HttpExchange exchange, int status, String contentType, String nomeArquivo,
			byte[] bytes) throws IOException {
		Headers headers = exchange.getResponseHeaders();
		headers.set("Content-Type", contentType);
		headers.set("Cache-Control", "no-store");
		headers.set("X-Content-Type-Options", "nosniff");
		headers.set("Content-Disposition",
				"attachment; filename=\"" + sanitizarNomeArquivo(nomeArquivo) + "\"");
		exchange.sendResponseHeaders(status, bytes.length);
		try (OutputStream out = exchange.getResponseBody()) {
			out.write(bytes);
		}
		return status;
	}

	private static int responderErro(HttpExchange exchange, int status, String codigo, String mensagem)
			throws IOException {
		return responderJson(exchange, status, new ErroJson(false, codigo,
				mensagem == null || mensagem.isBlank() ? "Falha ao processar a requisição." : mensagem));
	}

	private static int responderErroSeguro(HttpExchange exchange, int status, String codigo, String mensagem) {
		try {
			int atual = exchange.getResponseCode();
			if (atual != -1) {
				return atual;
			}
			return responderErro(exchange, status, codigo, mensagem);
		} catch (IOException | RuntimeException e) {
			return status;
		}
	}

	private static String sanitizarNomeArquivo(String nome) {
		if (nome == null || nome.isBlank()) {
			return "assinatura.p7";
		}
		String base;
		try {
			base = Path.of(nome).getFileName().toString();
		} catch (RuntimeException e) {
			base = nome;
		}
		String limpo = base.replaceAll("[\\r\\n\\\"\\\\]", "_");
		return limpo.isBlank() ? "assinatura.p7" : limpo;
	}

	private static boolean corsPermitido(ServicoRestConfig cfg, String origem) {
		if (cfg.origens().isEmpty() || origem == null) {
			return false;
		}
		for (String permitida : cfg.origens()) {
			if ("*".equals(permitida)) {
				return true;
			}
			if (normalizarOrigem(permitida).equalsIgnoreCase(normalizarOrigem(origem))) {
				return true;
			}
		}
		return false;
	}

	private static String normalizarOrigem(String origem) {
		if (origem == null) {
			return "";
		}
		String valor = origem.trim();
		while (valor.endsWith("/")) {
			valor = valor.substring(0, valor.length() - 1);
		}
		return valor;
	}

	private static void adicionarCabecalhosCors(HttpExchange exchange, ServicoRestConfig cfg, String origem) {
		Headers headers = exchange.getResponseHeaders();
		String permitido = cfg.origens().stream().anyMatch("*"::equals) ? "*" : origem;
		headers.set("Access-Control-Allow-Origin", permitido);
		headers.add("Vary", "Origin");
		headers.set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
		headers.set("Access-Control-Allow-Headers",
				"Content-Type, X-API-Key, Authorization, X-Certificado-Id, X-Certificado-Alias, "
						+ "X-Certificado-Credencial");
		headers.set("Access-Control-Max-Age", "600");
	}

	private static boolean comparacaoSegura(String esperado, String fornecido) {
		if (esperado == null || fornecido == null) {
			return false;
		}
		return MessageDigest.isEqual(esperado.getBytes(StandardCharsets.UTF_8),
				fornecido.getBytes(StandardCharsets.UTF_8));
	}

	private static String tokenFornecido(HttpExchange exchange) {
		String apiKey = cabecalho(exchange, "X-API-Key");
		if (apiKey != null && !apiKey.isBlank()) {
			return apiKey.trim();
		}
		String authorization = cabecalho(exchange, "Authorization");
		if (authorization != null && authorization.toLowerCase(Locale.ROOT).startsWith("bearer ")) {
			String token = authorization.substring("bearer ".length()).trim();
			return token.isEmpty() ? null : token;
		}
		return null;
	}

	private static String cabecalho(HttpExchange exchange, String nome) {
		for (Map.Entry<String, List<String>> entrada : exchange.getRequestHeaders().entrySet()) {
			if (entrada.getKey() != null && entrada.getKey().equalsIgnoreCase(nome)
					&& entrada.getValue() != null && !entrada.getValue().isEmpty()) {
				return entrada.getValue().get(0);
			}
		}
		return null;
	}

	private static Map<String, String> query(HttpExchange exchange) {
		Map<String, String> mapa = new LinkedHashMap<>();
		String bruta = exchange.getRequestURI().getRawQuery();
		if (bruta == null || bruta.isBlank()) {
			return mapa;
		}
		for (String par : bruta.split("&")) {
			if (par.isEmpty()) {
				continue;
			}
			int indice = par.indexOf('=');
			String nome = indice >= 0 ? par.substring(0, indice) : par;
			String valor = indice >= 0 ? par.substring(indice + 1) : "";
			try {
				nome = URLDecoder.decode(nome, StandardCharsets.UTF_8);
				valor = URLDecoder.decode(valor, StandardCharsets.UTF_8);
			} catch (IllegalArgumentException e) {
				throw new ServicoRestException(400, "PARAMETRO_INVALIDO",
						"Parâmetro de consulta inválido.");
			}
			mapa.put(nome, valor);
		}
		return mapa;
	}

	private static String normalizarCaminho(String caminho) {
		if (caminho == null || caminho.isBlank()) {
			return "/";
		}
		String normalizado = caminho;
		while (normalizado.length() > 1 && normalizado.endsWith("/")) {
			normalizado = normalizado.substring(0, normalizado.length() - 1);
		}
		return normalizado;
	}

	private static String mensagemRaiz(Throwable erro) {
		if (erro == null) {
			return "erro desconhecido";
		}
		Throwable atual = erro;
		while (atual.getCause() != null && atual.getCause() != atual) {
			atual = atual.getCause();
		}
		String mensagem = atual.getMessage();
		if (mensagem == null || mensagem.isBlank()) {
			return atual.getClass().getSimpleName();
		}
		return mensagem;
	}

	private static String lerVersao() {
		try (InputStream in = ServicoRestServer.class.getResourceAsStream("/plugin.properties")) {
			if (in != null) {
				Properties props = new Properties();
				props.load(in);
				String versao = props.getProperty("plugin.version");
				if (versao != null && !versao.isBlank() && !versao.contains("${")) {
					return versao.trim();
				}
			}
		} catch (IOException e) {
			log.debug("Não foi possível ler a versão do plugin: {}", e.getMessage());
		}
		return VERSAO_FALLBACK;
	}

	private static void limpar(char[] segredo) {
		if (segredo != null) {
			Arrays.fill(segredo, '\0');
		}
	}

	public record ErroJson(boolean ok, String codigo, String erro) {
	}

	public record HealthJson(String status, long uptimeMs, String versao) {
	}

	public record SessaoJson(boolean desbloqueado, String certificadoId, String alias, String rotulo) {
	}

	public record CertificadosJson(boolean ok, List<CertificadoRegistrado> certificados, SessaoJson sessao) {
	}

	public record CertificadoAtualJson(boolean desbloqueado, String certificadoId, String alias, String rotulo,
			CertificadoInfo certificado) {
	}

	public record LoteJson(boolean ok, List<ResultadoAssinatura> resultados) {
	}
}
