package com.dsg.nexusmod.certificado.certificado;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

import com.dsg.nexusmod.certificado.api.CertificadoInfo;
import com.dsg.nexusmod.certificado.api.OpcoesAssinatura;
import com.dsg.nexusmod.certificado.assinatura.AssinaturaService;
import com.dsg.nexusmod.certificado.assinatura.ResultadoOperacaoAssinatura;
import com.dsg.nexusmod.certificado.driver.A1Registro;
import com.dsg.nexusmod.certificado.driver.DriverA3;
import com.dsg.nexusmod.certificado.driver.DriverService;
import com.dsg.nexusmod.certificado.driver.Pkcs11ConfigWriter;

/**
 * Orquestra a abertura de keystores A1/A3/Windows, a listagem/seleção de
 * certificados e a assinatura com a seleção atual.
 */
public class CertificadoManager {

	private final A1Service a1Service;
	private final DriverService driverService;
	private final CertificadoService certificadoService;
	private final AssinaturaService assinaturaService;
	private final ReentrantLock operacao = new ReentrantLock();

	public CertificadoManager(A1Service a1Service, DriverService driverService,
			CertificadoService certificadoService, AssinaturaService assinaturaService) {
		this.a1Service = a1Service;
		this.driverService = driverService;
		this.certificadoService = certificadoService;
		this.assinaturaService = assinaturaService;
	}

	public List<CertificadoListado> listarA1(A1Registro registro, char[] senha) {
		if (registro == null) {
			throw new CertificadoException("Certificado A1 não informado.");
		}
		operacao.lock();
		try {
			A1KeyStore keyStore = null;
			try {
				keyStore = a1Service.abrir(registro, senha);
				return listar(keyStore, "a1:" + registro.id(), "A1");
			} finally {
				if (keyStore != null) {
					keyStore.close();
				}
				limpar(senha);
			}
		} finally {
			operacao.unlock();
		}
	}

	public List<CertificadoListado> listarA3(DriverA3 driver, char[] pin) {
		if (driver == null) {
			throw new CertificadoException("Driver PKCS#11 não informado.");
		}
		operacao.lock();
		try {
			Pkcs11ConfigWriter.Configuracao configuracao = driverService.prepararConfiguracao(driver);
			A3Pkcs11 keyStore = null;
			try {
				keyStore = new A3Pkcs11(configuracao.arquivo());
				keyStore.load(pin);
				return listar(keyStore, "a3:" + driver.id(), "A3");
			} finally {
				if (keyStore != null) {
					keyStore.close();
				}
				limpar(pin);
			}
		} finally {
			operacao.unlock();
		}
	}

	public List<CertificadoListado> listarWindowsMy() {
		operacao.lock();
		try {
			A3WindowsMY keyStore = new A3WindowsMY();
			try {
				keyStore.load(null);
				return listar(keyStore, "windows-my", "A3");
			} finally {
				keyStore.close();
			}
		} finally {
			operacao.unlock();
		}
	}

	private List<CertificadoListado> listar(TipoKeyStore keyStore, String id, String tipo) {
		List<Certificado> certificados = certificadoService.certificados(keyStore);
		List<CertificadoListado> resultado = new ArrayList<>();
		for (Certificado certificado : certificados) {
			CertificadoInfo info = CertificadoInfoMapper.paraInfo(certificado, id, tipo);
			resultado.add(new CertificadoListado(certificado.getAlias(), info));
		}
		return resultado;
	}

	public ResultadoOperacaoAssinatura assinar(SelecaoCertificado selecao, char[] credencial, byte[] conteudo,
			String nomeArquivo, Instant modificadoEm, OpcoesAssinatura opcoes) {
		operacao.lock();
		try {
			if (selecao == null) {
				throw new CertificadoException("Nenhum certificado selecionado.");
			}
			return switch (selecao.origem()) {
				case A1 -> assinarA1(selecao, credencial, conteudo, nomeArquivo, modificadoEm, opcoes);
				case PKCS11 -> assinarA3(selecao, credencial, conteudo, nomeArquivo, modificadoEm, opcoes);
				case WINDOWS_MY -> assinarWindows(selecao, credencial, conteudo, nomeArquivo, modificadoEm, opcoes);
			};
		} finally {
			limpar(credencial);
			operacao.unlock();
		}
	}

	private ResultadoOperacaoAssinatura assinarA1(SelecaoCertificado selecao, char[] credencial, byte[] conteudo,
			String nomeArquivo, Instant modificadoEm, OpcoesAssinatura opcoes) {
		A1Registro registro = a1Service.buscar(selecao.referenciaId());
		if (registro == null) {
			throw new CertificadoException("Certificado A1 selecionado não foi encontrado.");
		}
		A1KeyStore keyStore = null;
		try {
			keyStore = a1Service.abrir(registro, credencial);
			return executar(keyStore, selecao, conteudo, nomeArquivo, modificadoEm, opcoes, "A1");
		} finally {
			if (keyStore != null) {
				keyStore.close();
			}
			limpar(credencial);
		}
	}

	private ResultadoOperacaoAssinatura assinarA3(SelecaoCertificado selecao, char[] pin, byte[] conteudo,
			String nomeArquivo, Instant modificadoEm, OpcoesAssinatura opcoes) {
		DriverA3 driver = driverService.buscar(selecao.referenciaId());
		if (driver == null) {
			throw new CertificadoException("Driver PKCS#11 selecionado não foi encontrado.");
		}
		Pkcs11ConfigWriter.Configuracao configuracao = driverService.prepararConfiguracao(driver);
		A3Pkcs11 keyStore = null;
		try {
			keyStore = new A3Pkcs11(configuracao.arquivo());
			keyStore.load(pin);
			return executar(keyStore, selecao, conteudo, nomeArquivo, modificadoEm, opcoes, "A3");
		} finally {
			if (keyStore != null) {
				keyStore.close();
			}
			limpar(pin);
		}
	}

	private ResultadoOperacaoAssinatura assinarWindows(SelecaoCertificado selecao, char[] credencial, byte[] conteudo,
			String nomeArquivo, Instant modificadoEm, OpcoesAssinatura opcoes) {
		A3WindowsMY keyStore = new A3WindowsMY();
		try {
			keyStore.load(null);
			return executar(keyStore, selecao, conteudo, nomeArquivo, modificadoEm, opcoes, "A3");
		} finally {
			keyStore.close();
			limpar(credencial);
		}
	}

	private ResultadoOperacaoAssinatura executar(TipoKeyStore keyStore, SelecaoCertificado selecao, byte[] conteudo,
			String nomeArquivo, Instant modificadoEm, OpcoesAssinatura opcoes, String tipoCertificado) {
		List<Certificado> certificados = certificadoService.certificados(keyStore);
		if (certificados.isEmpty()) {
			throw new CertificadoException("Nenhum certificado com chave privada disponível foi encontrado.");
		}
		Certificado escolhido = null;
		if (selecao.alias() != null && !selecao.alias().isBlank()) {
			for (Certificado certificado : certificados) {
				if (selecao.alias().equals(certificado.getAlias())) {
					escolhido = certificado;
					break;
				}
			}
			if (escolhido == null) {
				throw new CertificadoException("O certificado selecionado não está mais disponível no dispositivo.");
			}
		} else {
			escolhido = certificados.get(0);
		}
		String nomeFinal = nomeArquivo == null || nomeArquivo.isBlank()
				? (opcoes != null && opcoes.nomeArquivo() != null ? opcoes.nomeArquivo() : "conteudo.bin")
				: nomeArquivo;
		return assinaturaService.assinar(conteudo, nomeFinal, modificadoEm, escolhido,
				selecao.idApi(), tipoCertificado, opcoes);
	}

	public static void limpar(char[] segredo) {
		if (segredo != null) {
			Arrays.fill(segredo, '\0');
		}
	}
}
