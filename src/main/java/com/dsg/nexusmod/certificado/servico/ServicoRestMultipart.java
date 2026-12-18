package com.dsg.nexusmod.certificado.servico;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parser restrito de {@code multipart/form-data} usado pelos endpoints REST.
 * Trabalha sobre bytes já limitados pelo servidor e não grava nada em disco.
 */
public final class ServicoRestMultipart {

	private static final int MAX_PARTES = 100;
	private static final Pattern PARAM_NAME = Pattern.compile("(?i)(?:^|;)\\s*name=\"?([^\";]+)\"?");
	private static final Pattern PARAM_FILENAME = Pattern.compile("(?i)(?:^|;)\\s*filename=\"?([^\";]+)\"?");

	public record Parte(String nome, String nomeArquivo, String contentType, byte[] conteudo) {
		public boolean ehArquivo() {
			return nomeArquivo != null && !nomeArquivo.isBlank();
		}
	}

	private final List<Parte> partes;

	private ServicoRestMultipart(List<Parte> partes) {
		this.partes = List.copyOf(partes);
	}

	public List<Parte> partes() {
		return partes;
	}

	public Optional<Parte> parte(String nome) {
		if (nome == null) {
			return Optional.empty();
		}
		return partes.stream().filter(p -> nome.equalsIgnoreCase(p.nome())).findFirst();
	}

	public List<Parte> arquivos() {
		return partes.stream().filter(Parte::ehArquivo).toList();
	}

	public Optional<Parte> primeiroArquivo() {
		return arquivos().stream().findFirst();
	}

	public static boolean ehMultipart(String contentType) {
		return contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("multipart/form-data");
	}

	public static String extrairBoundary(String contentType) {
		if (!ehMultipart(contentType)) {
			return null;
		}
		for (String trecho : contentType.split(";")) {
			String item = trecho.trim();
			if (item.toLowerCase(Locale.ROOT).startsWith("boundary=")) {
				String valor = item.substring("boundary=".length()).trim();
				if (valor.startsWith("\"") && valor.endsWith("\"") && valor.length() >= 2) {
					valor = valor.substring(1, valor.length() - 1);
				}
				return valor.isBlank() ? null : valor;
			}
		}
		return null;
	}

	public static ServicoRestMultipart parse(String contentType, byte[] corpo) {
		String boundaryTexto = extrairBoundary(contentType);
		if (boundaryTexto == null) {
			throw new ServicoRestException(400, "MULTIPART_INVALIDO",
					"Content-Type multipart/form-data sem boundary.");
		}
		if (corpo == null || corpo.length == 0) {
			throw new ServicoRestException(400, "CORPO_VAZIO", "Corpo da requisição vazio.");
		}
		byte[] boundary = ("--" + boundaryTexto).getBytes(StandardCharsets.ISO_8859_1);
		int pos = indexOf(corpo, boundary, 0);
		if (pos < 0) {
			throw new ServicoRestException(400, "MULTIPART_INVALIDO", "Boundary multipart não encontrado.");
		}
		List<Parte> encontradas = new ArrayList<>();
		while (pos >= 0 && encontradas.size() < MAX_PARTES) {
			int inicio = pos + boundary.length;
			if (inicio + 1 < corpo.length && corpo[inicio] == '-' && corpo[inicio + 1] == '-') {
				break;
			}
			if (inicio + 1 < corpo.length && corpo[inicio] == '\r' && corpo[inicio + 1] == '\n') {
				inicio += 2;
			} else if (inicio < corpo.length && corpo[inicio] == '\n') {
				inicio += 1;
			} else {
				throw new ServicoRestException(400, "MULTIPART_INVALIDO", "Delimitador multipart inválido.");
			}
			int fimCabecalhos = indexOf(corpo, new byte[] { '\r', '\n', '\r', '\n' }, inicio);
			int tamanhoSeparador = 4;
			if (fimCabecalhos < 0) {
				fimCabecalhos = indexOf(corpo, new byte[] { '\n', '\n' }, inicio);
				tamanhoSeparador = 2;
			}
			if (fimCabecalhos < 0) {
				throw new ServicoRestException(400, "MULTIPART_INVALIDO", "Cabeçalhos da parte multipart inválidos.");
			}
			String cabecalhos = new String(corpo, inicio, fimCabecalhos - inicio, StandardCharsets.ISO_8859_1);
			int inicioConteudo = fimCabecalhos + tamanhoSeparador;
			int proximo = indexOf(corpo, boundary, inicioConteudo);
			if (proximo < 0) {
				throw new ServicoRestException(400, "MULTIPART_INVALIDO", "Fim da parte multipart não encontrado.");
			}
			int fimConteudo = proximo;
			if (fimConteudo >= inicioConteudo + 2 && corpo[fimConteudo - 2] == '\r'
					&& corpo[fimConteudo - 1] == '\n') {
				fimConteudo -= 2;
			} else if (fimConteudo >= inicioConteudo + 1 && corpo[fimConteudo - 1] == '\n') {
				fimConteudo -= 1;
			}
			String disposicao = cabecalho(cabecalhos, "Content-Disposition");
			String tipoConteudo = cabecalho(cabecalhos, "Content-Type");
			String nome = parametro(PARAM_NAME, disposicao);
			String nomeArquivo = parametro(PARAM_FILENAME, disposicao);
			byte[] conteudo = Arrays.copyOfRange(corpo, inicioConteudo, Math.max(inicioConteudo, fimConteudo));
			encontradas.add(new Parte(nome, nomeArquivo, tipoConteudo, conteudo));
			pos = proximo;
		}
		if (encontradas.size() >= MAX_PARTES) {
			throw new ServicoRestException(413, "MULTIPART_INVALIDO",
					"Número máximo de partes multipart excedido.");
		}
		return new ServicoRestMultipart(encontradas);
	}

	private static String cabecalho(String cabecalhos, String nome) {
		for (String linha : cabecalhos.split("\\r?\\n")) {
			int pos = linha.indexOf(':');
			if (pos > 0 && linha.substring(0, pos).trim().equalsIgnoreCase(nome)) {
				return linha.substring(pos + 1).trim();
			}
		}
		return null;
	}

	private static String parametro(Pattern padrao, String valor) {
		if (valor == null) {
			return null;
		}
		Matcher matcher = padrao.matcher(valor);
		return matcher.find() ? matcher.group(1).trim() : null;
	}

	private static int indexOf(byte[] dados, byte[] alvo, int inicio) {
		if (alvo.length == 0 || dados.length < alvo.length) {
			return -1;
		}
		int max = dados.length - alvo.length;
		outer:
		for (int i = Math.max(0, inicio); i <= max; i++) {
			for (int j = 0; j < alvo.length; j++) {
				if (dados[i + j] != alvo[j]) {
					continue outer;
				}
			}
			return i;
		}
		return -1;
	}
}
