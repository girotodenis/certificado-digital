package com.dsg.nexusmod.certificado.certificado;

import java.security.cert.X509Certificate;
import java.time.Instant;

import com.dsg.nexusmod.certificado.api.CertificadoInfo;
import com.dsg.nexusmod.certificado.api.PessoaDto;
import com.dsg.nexusmod.certificado.util.Hashes;

/**
 * Converte o domínio de certificado nos DTOs públicos.
 */
public final class CertificadoInfoMapper {

	private CertificadoInfoMapper() {
	}

	public static CertificadoInfo paraInfo(Certificado certificado, String id, String tipo, boolean valido) {
		PessoaInfo pessoa = certificado.pessoaInfo();
		PessoaDto pessoaDto = new PessoaDto(
				pessoa.getTipoPessoa(),
				pessoa.isTipoPessoaJuridica() ? null : pessoa.getCpf(),
				pessoa.isTipoPessoaJuridica() ? pessoa.getCnpj() : null);
		return new CertificadoInfo(
				id,
				tipo,
				certificado.emitidoPara(),
				certificado.emitidoPor(),
				certificado.serial(),
				Hashes.iso(certificado.validoDeInstant()),
				Hashes.iso(certificado.validoAteInstant()),
				valido,
				pessoaDto);
	}

	public static CertificadoInfo paraInfo(Certificado certificado, String id, String tipo) {
		return paraInfo(certificado, id, tipo, certificado.isValido());
	}

	public static CertificadoInfo paraInfo(X509Certificate certificate) {
		Certificado wrapper = new Certificado(certificate);
		return paraInfo(wrapper, null, null, wrapper.isValidoEm(Instant.now()));
	}
}
