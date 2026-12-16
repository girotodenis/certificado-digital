package com.dsg.nexusmod.certificado.api;

/**
 * Descrição da credencial solicitada ao consumidor da API.
 */
public record CredencialSolicitacao(String tipo, String nome, String mensagem) {
}
