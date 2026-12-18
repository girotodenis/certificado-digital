package com.dsg.nexusmod.certificado.servico;

/**
 * Falha de configuração, ciclo de vida ou requisição do serviço REST.
 */
public class ServicoRestException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	private final int status;
	private final String codigo;

	public ServicoRestException(int status, String codigo, String mensagem) {
		super(mensagem);
		this.status = status;
		this.codigo = codigo;
	}

	public ServicoRestException(int status, String codigo, String mensagem, Throwable causa) {
		super(mensagem, causa);
		this.status = status;
		this.codigo = codigo;
	}

	public int status() {
		return status;
	}

	public String codigo() {
		return codigo;
	}
}
