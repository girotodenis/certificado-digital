package com.dsg.nexusmod.certificado.api;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.certificado.assinatura.AssinaturaGeradaBytes;
import com.dsg.nexusmod.certificado.assinatura.ResultadoOperacaoAssinatura;
import com.dsg.nexusmod.certificado.assinatura.ValidacaoService;
import com.dsg.nexusmod.certificado.certificado.A1Service;
import com.dsg.nexusmod.certificado.certificado.CertificadoException;
import com.dsg.nexusmod.certificado.certificado.CertificadoManager;
import com.dsg.nexusmod.certificado.certificado.SelecaoCertificado;
import com.dsg.nexusmod.certificado.certificado.SessaoCertificado;
import com.dsg.nexusmod.certificado.driver.A1Registro;
import com.dsg.nexusmod.certificado.driver.DriverA3;
import com.dsg.nexusmod.certificado.driver.DriverService;
import com.dsg.nexusmod.certificado.settings.CertificadoSettings;
import com.dsg.nexusmod.certificado.util.Hashes;

/**
 * Implementação pública da API do plugin. Nunca expõe KeyStore, PrivateKey,
 * PIN/senha ou classes do BouncyCastle.
 */
public class CertificadoDigitalApiImpl implements CertificadoDigitalApi {

	private static final Logger log = LoggerFactory.getLogger(CertificadoDigitalApiImpl.class);

	private final CertificadoManager manager;
	private final A1Service a1Service;
	private final DriverService driverService;
	private final CertificadoSettings settings;
	private final ValidacaoService validacaoService;
	private final SessaoCertificado sessaoCertificado;

	public CertificadoDigitalApiImpl(CertificadoManager manager, A1Service a1Service, DriverService driverService,
			CertificadoSettings settings, ValidacaoService validacaoService,
			SessaoCertificado sessaoCertificado) {
		this.manager = manager;
		this.a1Service = a1Service;
		this.driverService = driverService;
		this.settings = settings;
		this.validacaoService = validacaoService;
		this.sessaoCertificado = sessaoCertificado;
	}

	@Override
	public ResultadoAssinatura assinar(byte[] conteudo, OpcoesAssinatura opcoes, ProvedorCredenciais credenciais) {
		return assinarComBytes(conteudo, opcoes, credenciais).resultado();
	}

	/**
	 * Assina o conteúdo e devolve também os bytes CMS (.p7m/.p7s), usados pelo
	 * serviço REST e por consumidores internos que precisam do binário.
	 */
	public ResultadoOperacaoAssinatura assinarComBytes(byte[] conteudo, OpcoesAssinatura opcoes,
			ProvedorCredenciais credenciais) {
		String geradoEm = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();
		String nomeArquivo = opcoes == null ? null : opcoes.nomeArquivo();
		ArquivoInfo arquivoInfo = conteudo == null ? null : Hashes.arquivoInfo(conteudo, nomeArquivo, null);
		if (conteudo == null) {
			return erroOperacao(geradoEm, arquivoInfo, "Conteúdo a assinar não informado.");
		}
		if (opcoes == null || opcoes.certificadoId() == null || opcoes.certificadoId().isBlank()) {
			return erroOperacao(geradoEm, arquivoInfo, "Identificador do certificado não informado.");
		}
		try {
			SelecaoCertificado selecao = resolverSelecao(opcoes, credenciais);
			if (sessaoCertificado != null) {
				SelecaoCertificado daSessao = sessaoCertificado.selecaoCompativel(selecao);
				if (daSessao != null) {
					selecao = daSessao;
				}
			}
			char[] credencial = solicitarCredencial(selecao, credenciais);
			if (precisaCredencial(selecao) && credencial == null) {
				return erroOperacao(geradoEm, arquivoInfo,
						"Operação cancelada: senha/PIN não informado.");
			}
			return manager.assinar(selecao, credencial, conteudo, nomeArquivo, null, opcoes);
		} catch (CertificadoException e) {
			log.warn("Falha ao assinar pela API: {}", e.getMessage());
			return erroOperacao(geradoEm, arquivoInfo, e.getMessage());
		} catch (RuntimeException e) {
			log.error("Erro inesperado ao assinar pela API", e);
			return erroOperacao(geradoEm, arquivoInfo, "Falha inesperada ao assinar o conteúdo.");
		}
	}

	private static ResultadoOperacaoAssinatura erroOperacao(String geradoEm, ArquivoInfo arquivoInfo,
			String mensagem) {
		return new ResultadoOperacaoAssinatura(
				ResultadoAssinatura.erro(geradoEm, arquivoInfo, mensagem),
				List.<AssinaturaGeradaBytes>of());
	}

	@Override
	public ResultadoValidacao validar(byte[] conteudo, byte[] assinatura, TipoAssinatura tipo) {
		try {
			return validacaoService.validar(conteudo, assinatura, tipo);
		} catch (CertificadoException e) {
			log.warn("Falha ao validar pela API: {}", e.getMessage());
			return ResultadoValidacao.erro(tipo == null ? null : tipo.name(), null, e.getMessage());
		} catch (RuntimeException e) {
			log.error("Erro inesperado ao validar pela API", e);
			return ResultadoValidacao.erro(tipo == null ? null : tipo.name(), null,
					"Falha inesperada ao validar a assinatura.");
		}
	}

	@Override
	public List<CertificadoRegistrado> listarCertificadosRegistrados() {
		List<CertificadoRegistrado> resultado = new ArrayList<>();
		for (A1Registro registro : a1Service.listar()) {
			resultado.add(new CertificadoRegistrado("a1:" + registro.id(), "A1", registro.nome(),
					"Arquivo A1 gerenciado (" + registro.tipo() + ")", true));
		}
		for (DriverA3 driver : driverService.todos()) {
			String descricao = driver.libraryPath() + (driver.padrao() ? " (padrão)" : "");
			resultado.add(new CertificadoRegistrado("a3:" + driver.id(), "A3", driver.nome(), descricao, true));
		}
		if (windowsStoreDisponivel()) {
			resultado.add(new CertificadoRegistrado("windows-my", "A3",
					"Repositório do Windows (Windows-MY)",
					"Certificados do repositório pessoal do Microsoft Windows", false));
		}
		return List.copyOf(resultado);
	}

	private boolean windowsStoreDisponivel() {
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		return settings.isUsarWindowsStore() && os.contains("win");
	}

	private SelecaoCertificado resolverSelecao(OpcoesAssinatura opcoes, ProvedorCredenciais credenciais) {
		String id = opcoes.certificadoId().trim();
		if ("windows-my".equalsIgnoreCase(id)) {
			return SelecaoCertificado.windowsMy(opcoes.alias(), null);
		}
		if (id.startsWith("a1:")) {
			long a1Id = parseId(id, "a1:");
			A1Registro registro = a1Service.buscar(a1Id);
			if (registro == null) {
				throw new CertificadoException("Certificado A1 não encontrado: " + id);
			}
			return SelecaoCertificado.a1(registro, opcoes.alias(), null);
		}
		if (id.startsWith("a3:")) {
			long driverId = parseId(id, "a3:");
			DriverA3 driver = driverService.buscar(driverId);
			if (driver == null) {
				throw new CertificadoException("Driver PKCS#11 não encontrado: " + id);
			}
			return SelecaoCertificado.pkcs11(driver, opcoes.alias(), null);
		}
		throw new CertificadoException("Identificador de certificado inválido: " + id);
	}

	private static long parseId(String id, String prefixo) {
		try {
			return Long.parseLong(id.substring(prefixo.length()));
		} catch (NumberFormatException e) {
			throw new CertificadoException("Identificador de certificado inválido: " + id);
		}
	}

	private static boolean precisaCredencial(SelecaoCertificado selecao) {
		return selecao.origem() == SelecaoCertificado.Origem.A1
				|| selecao.origem() == SelecaoCertificado.Origem.PKCS11;
	}

	private char[] solicitarCredencial(SelecaoCertificado selecao, ProvedorCredenciais credenciais) {
		if (selecao.origem() == SelecaoCertificado.Origem.WINDOWS_MY) {
			return null;
		}
		if (sessaoCertificado != null) {
			char[] cache = sessaoCertificado.credencialPara(selecao);
			if (cache != null) {
				return cache;
			}
		}
		if (credenciais == null) {
			return null;
		}
		String tipo = selecao.origem() == SelecaoCertificado.Origem.A1 ? "A1" : "A3";
		String mensagem = tipo.equals("A1")
				? "Informe a senha do certificado A1 selecionado."
				: "Informe o PIN do token A3 selecionado.";
		return credenciais.solicitar(new CredencialSolicitacao(tipo, selecao.rotulo(), mensagem));
	}
}
