package com.dsg.nexusmod.certificado.servico;

/**
 * Status público do serviço REST para a tela de administração e o endpoint
 * {@code GET /api/servico}.
 */
public record ServicoRestStatus(String estado, boolean rodando, String iniciadoEm, long uptimeMs, String host,
		int porta, int portaEfetiva, boolean https, String url, String versao, String erro,
		HttpsCertificadoInfo certificadoHttps, ServicoRestStatistics.Snapshot estatisticas,
		ServicoRestMemoria.MemoriaInfo memoria) {
}
