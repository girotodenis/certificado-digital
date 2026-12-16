package com.dsg.nexusmod.certificado.certificado;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PessoaInfoTest {

	@Test
	void deveExtrairDadosDePessoaFisica() {
		PessoaInfo info = new PessoaInfo();
		info.addOID(PessoaInfo.OID_DADOS_PF, "01012000123456789011234567890112345SSP/SP");
		info.addOID(PessoaInfo.PF_TITULO_ELEITOR, "123456789012");
		info.addOID(PessoaInfo.PF_DADOS_INSS1, "123456789012");

		assertEquals("PF", info.getTipoPessoa());
		assertEquals("01012000", info.getDataDeNascimento());
		assertEquals("12345678901", info.getCpf());
		assertEquals("12345678901", info.getPis());
		assertEquals("12345", info.getRg());
		assertEquals("SSP/SP", info.getOrgaoExpedidor());
		assertEquals("123456789012", info.getTituloEleitor());
		assertEquals("123456789012", info.getInss());
	}

	@Test
	void deveExtrairDadosDePessoaJuridica() {
		PessoaInfo info = new PessoaInfo();
		info.addOID(PessoaInfo.OID_CNPJ, "12345678000199");
		info.addOID(PessoaInfo.OID_NOME_PJ, "EMPRESA TESTE LTDA");

		assertTrue(info.isTipoPessoaJuridica());
		assertEquals("PJ", info.getTipoPessoa());
		assertEquals("12345678000199", info.getCnpj());
		assertEquals("EMPRESA TESTE LTDA", info.getNomePessoaJuridica());
		assertNull(info.getCpf());
	}

	@Test
	void dadosCurtosOuMalformadosNaoDevemLancar() {
		PessoaInfo info = new PessoaInfo();
		assertDoesNotThrow(() -> info.addOID(PessoaInfo.OID_DADOS_PF, "123"));
		assertDoesNotThrow(() -> info.addOID(PessoaInfo.OID_DADOS_PJ, ""));
		assertDoesNotThrow(() -> info.addOID(null, "abc"));
		assertDoesNotThrow(() -> info.addOID(PessoaInfo.OID_CNPJ, null));
		assertEquals("123", info.getDataDeNascimento());
		assertNull(info.getCpf());
	}
}
