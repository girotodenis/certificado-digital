package com.dsg.nexusmod.certificado.certificado;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.bouncycastle.asn1.ASN1Encodable;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.ASN1Sequence;
import org.bouncycastle.asn1.DEROctetString;
import org.bouncycastle.asn1.DERSequence;
import org.bouncycastle.asn1.DERTaggedObject;
import org.junit.jupiter.api.Test;

class UtilBouncyCastleTest {

	@Test
	void deveExtrairSequenciaEConverterValorDeOtherName() throws Exception {
		DERSequence otherName = new DERSequence(new ASN1Encodable[] {
				new ASN1ObjectIdentifier(PessoaInfo.OID_DADOS_PF),
				new DERTaggedObject(true, 0,
						new DEROctetString("01012000123456789011".getBytes(StandardCharsets.UTF_8))),
		});
		byte[] encoded = otherName.getEncoded();

		ASN1Sequence sequence = UtilBouncyCastle.extractSequence(encoded);
		assertNotNull(sequence);
		assertEquals(PessoaInfo.OID_DADOS_PF, sequence.getObjectAt(0).toString());
		assertEquals("01012000123456789011", UtilBouncyCastle.convertDERtoString(sequence));

		ASN1Sequence viaItem = UtilBouncyCastle.extractSequence(List.of(0, encoded));
		assertNotNull(viaItem);
		assertEquals("01012000123456789011", UtilBouncyCastle.convertDERtoString(viaItem));
	}

	@Test
	void dadosInvalidosRetornamNuloOuVazio() {
		assertNull(UtilBouncyCastle.extractSequence(new byte[] { 1, 2, 3 }));
		assertNull(UtilBouncyCastle.extractSequence((byte[]) null));
		assertNull(UtilBouncyCastle.extractSequence((List<?>) null));
		assertEquals("", UtilBouncyCastle.convertDERtoString(null));
	}
}
