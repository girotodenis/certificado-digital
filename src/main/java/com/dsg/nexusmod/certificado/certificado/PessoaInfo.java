package com.dsg.nexusmod.certificado.certificado;

/**
 * Dados de pessoa física/jurídica extraídos das extensões ICP-Brasil do
 * certificado.
 */
public class PessoaInfo {

	public static final String OID_DADOS_PF = "2.16.76.1.3.1";
	public static final String OID_DADOS_PJ = "2.16.76.1.3.4";
	public static final String OID_CNPJ = "2.16.76.1.3.3";
	public static final String PF_TITULO_ELEITOR = "2.16.76.1.3.5";
	public static final String PJ_TITULO_ELEITOR = "2.16.76.1.3.5";
	public static final String PF_DADOS_INSS1 = "2.16.76.1.3.6";
	public static final String PJ_DADOS_INSS = "2.16.76.1.3.7";
	public static final String OID_NOME_PJ = "2.16.76.1.3.8";
	public static final String OID_DADOS_IDENTIDADE_CIVIL = "2.16.76.1.3.9";

	private String dataDeNascimento;
	private String cpf;
	private String pis;
	private String rg;
	private String orgaoExpedidor;
	private String tituloEleitor;
	private String inss;
	private String identidadeCivil;

	private boolean tipoPessoaJuridica = false;
	private String cnpj;
	private String nomePessoaJuridica;

	public void addOID(String oid, String infoOID) {
		if (oid == null || infoOID == null) {
			return;
		}
		switch (oid) {
			case OID_DADOS_PF -> {
				atribuir(parte(infoOID, 0, 8), valor -> dataDeNascimento = valor);
				atribuir(parte(infoOID, 8, 19), valor -> cpf = valor);
				atribuir(parte(infoOID, 19, 30), valor -> pis = valor);
				atribuir(parte(infoOID, 30, 35), valor -> rg = valor);
				atribuir(parte(infoOID, 35, 45), valor -> orgaoExpedidor = valor);
			}
			case PF_TITULO_ELEITOR -> tituloEleitor = infoOID;
			case PF_DADOS_INSS1, PJ_DADOS_INSS -> atribuir(parte(infoOID, 0, 12), valor -> inss = valor);
			case OID_DADOS_IDENTIDADE_CIVIL -> atribuir(parte(infoOID, 0, 11), valor -> identidadeCivil = valor);
			case OID_CNPJ -> {
				cnpj = infoOID;
				tipoPessoaJuridica = true;
			}
			case OID_NOME_PJ -> {
				nomePessoaJuridica = infoOID;
				tipoPessoaJuridica = true;
			}
			case OID_DADOS_PJ -> {
				atribuir(parte(infoOID, 0, 8), valor -> dataDeNascimento = valor);
				atribuir(parte(infoOID, 8, 19), valor -> cpf = valor);
				atribuir(parte(infoOID, 19, 30), valor -> pis = valor);
				atribuir(parte(infoOID, 30, 41), valor -> rg = valor);
				atribuir(parte(infoOID, 41, 47), valor -> orgaoExpedidor = valor);
				tipoPessoaJuridica = true;
			}
			default -> {
				// OID não reconhecido é ignorado
			}
		}
	}

	private static void atribuir(String valor, java.util.function.Consumer<String> setter) {
		if (valor != null && !valor.isEmpty()) {
			setter.accept(valor);
		}
	}

	private static String parte(String valor, int inicio, int fim) {
		if (valor == null || inicio >= valor.length()) {
			return null;
		}
		return valor.substring(inicio, Math.min(fim, valor.length()));
	}

	public String getDataDeNascimento() {
		return dataDeNascimento;
	}

	public String getCpf() {
		return cpf;
	}

	public String getPis() {
		return pis;
	}

	public String getRg() {
		return rg;
	}

	public String getTituloEleitor() {
		return tituloEleitor;
	}

	public String getInss() {
		return inss;
	}

	public String getIdentidadeCivil() {
		return identidadeCivil;
	}

	public String getOrgaoExpedidor() {
		return orgaoExpedidor;
	}

	public boolean isTipoPessoaJuridica() {
		return tipoPessoaJuridica;
	}

	public String getCnpj() {
		return cnpj;
	}

	public String getNomePessoaJuridica() {
		return nomePessoaJuridica;
	}

	public String getTipoPessoa() {
		if (tipoPessoaJuridica || cnpj != null) {
			return "PJ";
		}
		if (cpf != null || dataDeNascimento != null || rg != null || pis != null) {
			return "PF";
		}
		return null;
	}
}
