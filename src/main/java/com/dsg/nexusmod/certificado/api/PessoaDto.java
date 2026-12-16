package com.dsg.nexusmod.certificado.api;

/**
 * Dados de pessoa física/jurídica no JSON de retorno.
 */
public record PessoaDto(String tipo, String cpf, String cnpj) {
}
