package com.dsg.nexusmod.certificado.api;

/**
 * Opções de uma operação de assinatura. Campos nulos usam os padrões das
 * configurações do plugin.
 */
public record OpcoesAssinatura(String certificadoId, String alias, String nomeArquivo,
		Boolean gerarAnexada, Boolean gerarDestacada, String algoritmo, Boolean incluirCadeia,
		Boolean bloquearCertificadoVencido) {

	public static OpcoesAssinatura padrao(String certificadoId) {
		return new OpcoesAssinatura(certificadoId, null, null, null, null, null, null, null);
	}

	public static Builder builder(String certificadoId) {
		return new Builder(certificadoId);
	}

	public static final class Builder {
		private final String certificadoId;
		private String alias;
		private String nomeArquivo;
		private Boolean gerarAnexada;
		private Boolean gerarDestacada;
		private String algoritmo;
		private Boolean incluirCadeia;
		private Boolean bloquearCertificadoVencido;

		private Builder(String certificadoId) {
			this.certificadoId = certificadoId;
		}

		public Builder alias(String alias) {
			this.alias = alias;
			return this;
		}

		public Builder nomeArquivo(String nomeArquivo) {
			this.nomeArquivo = nomeArquivo;
			return this;
		}

		public Builder gerarAnexada(Boolean gerarAnexada) {
			this.gerarAnexada = gerarAnexada;
			return this;
		}

		public Builder gerarDestacada(Boolean gerarDestacada) {
			this.gerarDestacada = gerarDestacada;
			return this;
		}

		public Builder algoritmo(String algoritmo) {
			this.algoritmo = algoritmo;
			return this;
		}

		public Builder incluirCadeia(Boolean incluirCadeia) {
			this.incluirCadeia = incluirCadeia;
			return this;
		}

		public Builder bloquearCertificadoVencido(Boolean bloquearCertificadoVencido) {
			this.bloquearCertificadoVencido = bloquearCertificadoVencido;
			return this;
		}

		public OpcoesAssinatura build() {
			return new OpcoesAssinatura(certificadoId, alias, nomeArquivo, gerarAnexada,
					gerarDestacada, algoritmo, incluirCadeia, bloquearCertificadoVencido);
		}
	}
}
