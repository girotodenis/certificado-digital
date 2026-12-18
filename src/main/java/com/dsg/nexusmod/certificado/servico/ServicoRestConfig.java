package com.dsg.nexusmod.certificado.servico;

import java.util.Arrays;
import java.util.List;

import com.dsg.nexusmod.certificado.settings.CertificadoSettings;

/**
 * Snapshot imutável e validado das configurações do serviço REST.
 */
public record ServicoRestConfig(String host, int porta, boolean https, List<String> origens, String token,
		boolean credencialRequisicao, long maxUploadBytes, int timeoutSegundos, String certificadoId,
		String certificadoAlias) {

	public ServicoRestConfig {
		origens = origens == null ? List.of() : List.copyOf(origens);
		token = token == null ? "" : token.trim();
		certificadoId = certificadoId == null ? "" : certificadoId.trim();
		certificadoAlias = certificadoAlias == null ? "" : certificadoAlias.trim();
	}

	public static ServicoRestConfig from(CertificadoSettings settings) {
		if (settings == null) {
			throw new ServicoRestException(400, "CONFIG_INVALIDA", "Configurações do plugin não disponíveis.");
		}
		String host = settings.servicoHost();
		if (host == null || host.isBlank()) {
			host = CertificadoSettings.SERVICO_HOST_PADRAO;
		}
		int porta = parsePorta(settings.servicoPorta());
		boolean https = settings.isServicoHttps();
		if (!https && !isLoopback(host)) {
			throw new ServicoRestException(400, "CONFIG_INVALIDA",
					"HTTPS é obrigatório quando o serviço não está restrito ao loopback.");
		}
		long maxMb = parseFaixa(settings.servicoMaxUploadMb(), 50, 1, 10240);
		int timeout = (int) parseFaixa(settings.servicoTimeoutSegundos(), 120, 1, 3600);
		List<String> origens = Arrays.stream(settings.servicoOrigens().split(","))
				.map(String::trim)
				.filter(item -> !item.isEmpty())
				.toList();
		return new ServicoRestConfig(host, porta, https, origens, settings.servicoToken(),
				settings.isServicoCredencialRequisicao(), maxMb * 1024L * 1024L, timeout,
				settings.servicoCertificado(), settings.servicoCertificadoAlias());
	}

	public boolean tokenObrigatorio() {
		return !token.isBlank();
	}

	public String url(int portaEfetiva) {
		int p = portaEfetiva > 0 ? portaEfetiva : porta;
		return (https ? "https" : "http") + "://" + host + ":" + p;
	}

	public static boolean isLoopback(String host) {
		if (host == null) {
			return false;
		}
		String normalizado = host.trim().toLowerCase();
		return "localhost".equals(normalizado) || "::1".equals(normalizado) || "[::1]".equals(normalizado)
				|| "127.0.0.1".equals(normalizado) || normalizado.startsWith("127.");
	}

	private static int parsePorta(String valor) {
		if (valor == null || valor.isBlank()) {
			return Integer.parseInt(CertificadoSettings.SERVICO_PORTA_PADRAO);
		}
		try {
			int porta = Integer.parseInt(valor.trim());
			if (porta < 0 || porta > 65535) {
				throw new ServicoRestException(400, "CONFIG_INVALIDA",
						"Porta do serviço REST inválida: use um valor entre 0 e 65535.");
			}
			return porta;
		} catch (NumberFormatException e) {
			throw new ServicoRestException(400, "CONFIG_INVALIDA", "Porta do serviço REST inválida.");
		}
	}

	private static long parseFaixa(String valor, long padrao, long min, long max) {
		if (valor == null || valor.isBlank()) {
			return padrao;
		}
		try {
			long numero = Long.parseLong(valor.trim());
			if (numero < min || numero > max) {
				throw new ServicoRestException(400, "CONFIG_INVALIDA",
						"Valor fora da faixa permitida (" + min + " a " + max + "): " + valor);
			}
			return numero;
		} catch (NumberFormatException e) {
			throw new ServicoRestException(400, "CONFIG_INVALIDA",
					"Valor numérico inválido no serviço REST: " + valor);
		}
	}
}
