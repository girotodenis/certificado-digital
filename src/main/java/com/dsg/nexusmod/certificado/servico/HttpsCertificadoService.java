package com.dsg.nexusmod.certificado.servico;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringWriter;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Key;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.List;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.ExtendedKeyUsage;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.asn1.x509.KeyUsage;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.certificado.certificado.A1KeyStore;

/**
 * Gerencia o keystore PKCS#12 usado pelo HTTPS do serviço REST: geração de
 * certificado autoassinado local, importação de arquivo do usuário e criação
 * do {@link SSLContext}. Senhas nunca são logadas; o keystore importado é
 * convertido para uma cópia gerenciada com senha aleatória restrita.
 */
public class HttpsCertificadoService {

	private static final Logger log = LoggerFactory.getLogger(HttpsCertificadoService.class);

	private static final String ALIAS_SERVIDOR = "servidor";
	private static final String ARQUIVO_KEYSTORE = "keystore.p12";
	private static final String ARQUIVO_SENHA = "keystore.pass";
	private static final int VALIDADE_PADRAO_DIAS = 365;

	private final Path diretorio;
	private final Path keystore;
	private final Path senhaArquivo;

	public HttpsCertificadoService(Path diretorio) {
		this.diretorio = (diretorio == null ? Path.of("certificado-digital", "https") : diretorio)
				.toAbsolutePath().normalize();
		this.keystore = this.diretorio.resolve(ARQUIVO_KEYSTORE);
		this.senhaArquivo = this.diretorio.resolve(ARQUIVO_SENHA);
	}

	public Path getDiretorio() {
		return diretorio;
	}

	public Path getKeystore() {
		return keystore;
	}

	public synchronized HttpsCertificadoInfo infoAtual() {
		if (!Files.isRegularFile(keystore)) {
			return null;
		}
		char[] senha = lerSenha();
		try (InputStream in = Files.newInputStream(keystore)) {
			KeyStore ks = KeyStore.getInstance("PKCS12");
			ks.load(in, senha);
			X509Certificate cert = primeiroCertificado(ks);
			return cert == null ? null : descrever(cert);
		} catch (ServicoRestException e) {
			throw e;
		} catch (Exception e) {
			throw new ServicoRestException(500, "HTTPS_CERTIFICADO",
					"Não foi possível ler o certificado HTTPS gerenciado.", e);
		} finally {
			limpar(senha);
		}
	}

	public synchronized SSLContext criarSslContext() {
		if (infoAtual() == null) {
			gerarAutoassinado(VALIDADE_PADRAO_DIAS);
		}
		char[] senha = lerSenha();
		try (InputStream in = Files.newInputStream(keystore)) {
			KeyStore ks = KeyStore.getInstance("PKCS12");
			ks.load(in, senha);
			KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
			kmf.init(ks, senha);
			SSLContext contexto = SSLContext.getInstance("TLS");
			contexto.init(kmf.getKeyManagers(), null, new SecureRandom());
			return contexto;
		} catch (ServicoRestException e) {
			throw e;
		} catch (Exception e) {
			throw new ServicoRestException(500, "HTTPS_CERTIFICADO",
					"Não foi possível preparar o SSLContext do serviço REST.", e);
		} finally {
			limpar(senha);
		}
	}

	public synchronized HttpsCertificadoInfo gerarAutoassinado(int validadeDias) {
		int dias = validadeDias <= 0 ? VALIDADE_PADRAO_DIAS : Math.min(validadeDias, 3650);
		char[] novaSenha = null;
		try {
			KeyPairGenerator gerador = KeyPairGenerator.getInstance("RSA");
			gerador.initialize(2048);
			KeyPair chaves = gerador.generateKeyPair();
			Instant agora = Instant.now();
			X500Name nome = new X500Name("CN=NexusMod Certificado Digital, O=DSG");
			JcaX509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
					nome,
					new BigInteger(64, new SecureRandom()),
					Date.from(agora.minus(5, ChronoUnit.MINUTES)),
					Date.from(agora.plus(dias, ChronoUnit.DAYS)),
					nome,
					chaves.getPublic());
			builder.addExtension(Extension.basicConstraints, true, new BasicConstraints(false));
			builder.addExtension(Extension.keyUsage, true,
					new KeyUsage(KeyUsage.digitalSignature | KeyUsage.keyEncipherment));
			builder.addExtension(Extension.extendedKeyUsage, false,
					new ExtendedKeyUsage(KeyPurposeId.id_kp_serverAuth));
			GeneralNames sans = new GeneralNames(new GeneralName[] {
					new GeneralName(GeneralName.dNSName, "localhost"),
					new GeneralName(GeneralName.iPAddress, "127.0.0.1"),
					new GeneralName(GeneralName.iPAddress, "::1"),
			});
			builder.addExtension(Extension.subjectAlternativeName, false, sans);
			ContentSigner assinador = new JcaContentSignerBuilder("SHA256withRSA").build(chaves.getPrivate());
			X509Certificate certificado = new JcaX509CertificateConverter()
					.getCertificate(builder.build(assinador));

			novaSenha = gerarSenha();
			KeyStore ks = KeyStore.getInstance("PKCS12");
			ks.load(null, null);
			ks.setKeyEntry(ALIAS_SERVIDOR, chaves.getPrivate(), novaSenha, new Certificate[] { certificado });
			persistir(ks, novaSenha);
			log.info("Certificado HTTPS autoassinado gerado (validade {} dias).", dias);
			return descrever(certificado);
		} catch (ServicoRestException e) {
			throw e;
		} catch (Exception e) {
			throw new ServicoRestException(500, "HTTPS_CERTIFICADO",
					"Não foi possível gerar o certificado HTTPS autoassinado.", e);
		} finally {
			limpar(novaSenha);
		}
	}

	public synchronized HttpsCertificadoInfo importar(Path arquivo, char[] senha) {
		if (arquivo == null || !Files.isRegularFile(arquivo)) {
			throw new ServicoRestException(400, "HTTPS_CERTIFICADO",
					"Arquivo de certificado HTTPS não encontrado.");
		}
		if (senha == null) {
			throw new ServicoRestException(400, "HTTPS_CERTIFICADO",
					"Informe a senha do arquivo de certificado HTTPS.");
		}
		char[] novaSenha = null;
		try {
			String tipo = A1KeyStore.detectarTipo(arquivo);
			PrivateKey chave = null;
			Certificate[] cadeia = null;
			try (InputStream in = Files.newInputStream(arquivo)) {
				KeyStore origem = KeyStore.getInstance(tipo);
				origem.load(in, senha);
				Enumeration<String> aliases = origem.aliases();
				while (aliases.hasMoreElements()) {
					String alias = aliases.nextElement();
					if (!origem.isKeyEntry(alias)) {
						continue;
					}
					Key candidata;
					try {
						candidata = origem.getKey(alias, senha);
					} catch (Exception e) {
						candidata = null;
					}
					if (candidata instanceof PrivateKey privada) {
						Certificate[] candidataCadeia = origem.getCertificateChain(alias);
						if (candidataCadeia == null || candidataCadeia.length == 0) {
							Certificate simples = origem.getCertificate(alias);
							if (simples != null) {
								candidataCadeia = new Certificate[] { simples };
							}
						}
						if (candidataCadeia != null && candidataCadeia.length > 0
								&& candidataCadeia[0] instanceof X509Certificate) {
							chave = privada;
							cadeia = candidataCadeia;
							break;
						}
					}
				}
			}
			if (chave == null || cadeia == null) {
				throw new ServicoRestException(400, "HTTPS_CERTIFICADO",
						"O arquivo não possui certificado com chave privada (verifique o arquivo e a senha).");
			}
			novaSenha = gerarSenha();
			KeyStore destino = KeyStore.getInstance("PKCS12");
			destino.load(null, null);
			destino.setKeyEntry(ALIAS_SERVIDOR, chave, novaSenha, cadeia);
			persistir(destino, novaSenha);
			X509Certificate certificado = (X509Certificate) cadeia[0];
			log.info("Certificado HTTPS importado: {}", certificado.getSubjectX500Principal().getName());
			return descrever(certificado);
		} catch (ServicoRestException e) {
			throw e;
		} catch (Exception e) {
			throw new ServicoRestException(400, "HTTPS_CERTIFICADO",
					"Não foi possível importar o certificado HTTPS. Verifique o arquivo e a senha.", e);
		} finally {
			limpar(novaSenha);
		}
	}

	public synchronized String certificadoPublicoPem() {
		if (!Files.isRegularFile(keystore)) {
			throw new ServicoRestException(404, "HTTPS_CERTIFICADO",
					"Nenhum certificado HTTPS configurado.");
		}
		char[] senha = lerSenha();
		try (InputStream in = Files.newInputStream(keystore)) {
			KeyStore ks = KeyStore.getInstance("PKCS12");
			ks.load(in, senha);
			X509Certificate cert = primeiroCertificado(ks);
			if (cert == null) {
				throw new ServicoRestException(404, "HTTPS_CERTIFICADO",
						"Nenhum certificado HTTPS encontrado no keystore.");
			}
			StringWriter writer = new StringWriter();
			try (JcaPEMWriter pem = new JcaPEMWriter(writer)) {
				pem.writeObject(cert);
			}
			return writer.toString();
		} catch (ServicoRestException e) {
			throw e;
		} catch (Exception e) {
			throw new ServicoRestException(500, "HTTPS_CERTIFICADO",
					"Não foi possível exportar o certificado HTTPS.", e);
		} finally {
			limpar(senha);
		}
	}

	public static HttpsCertificadoInfo descrever(X509Certificate certificado) {
		if (certificado == null) {
			return null;
		}
		Instant agora = Instant.now();
		Instant de = certificado.getNotBefore().toInstant();
		Instant ate = certificado.getNotAfter().toInstant();
		boolean valido = !agora.isBefore(de) && !agora.isAfter(ate);
		long dias = ChronoUnit.DAYS.between(agora, ate);
		String fingerprint;
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(certificado.getEncoded());
			fingerprint = HexFormat.ofDelimiter(":").withUpperCase().formatHex(digest);
		} catch (Exception e) {
			fingerprint = "";
		}
		List<String> sans = new ArrayList<>();
		try {
			var nomes = certificado.getSubjectAlternativeNames();
			if (nomes != null) {
				for (List<?> item : nomes) {
					if (item == null || item.size() < 2) {
						continue;
					}
					Object tipo = item.get(0);
					Object valor = item.get(1);
					if (tipo instanceof Integer inteiro) {
						if (inteiro == GeneralName.dNSName) {
							sans.add("DNS:" + valor);
						} else if (inteiro == GeneralName.iPAddress) {
							sans.add("IP:" + valor);
						}
					}
				}
			}
		} catch (Exception e) {
			log.debug("Não foi possível ler os SANs do certificado HTTPS: {}", e.getMessage());
		}
		return new HttpsCertificadoInfo(
				certificado.getSubjectX500Principal().getName(),
				certificado.getIssuerX500Principal().getName(),
				de.toString(),
				ate.toString(),
				valido,
				dias,
				fingerprint,
				sans,
				certificado.getPublicKey().getAlgorithm());
	}

	private static X509Certificate primeiroCertificado(KeyStore ks) throws Exception {
		Enumeration<String> aliases = ks.aliases();
		X509Certificate primeiro = null;
		while (aliases.hasMoreElements()) {
			String alias = aliases.nextElement();
			Certificate cert = ks.getCertificate(alias);
			if (cert instanceof X509Certificate x509) {
				if (ks.isKeyEntry(alias)) {
					return x509;
				}
				if (primeiro == null) {
					primeiro = x509;
				}
			}
		}
		return primeiro;
	}

	private void persistir(KeyStore ks, char[] senha) throws Exception {
		criarDiretorio();
		Path tempKeystore = Files.createTempFile(diretorio, "keystore-", ".tmp");
		try {
			try (OutputStream out = Files.newOutputStream(tempKeystore)) {
				ks.store(out, senha);
			}
			restringirArquivo(tempKeystore);
			mover(tempKeystore, keystore);
		} finally {
			Files.deleteIfExists(tempKeystore);
		}
		Path tempSenha = Files.createTempFile(diretorio, "senha-", ".tmp");
		try {
			Files.writeString(tempSenha, new String(senha), StandardCharsets.UTF_8);
			restringirArquivo(tempSenha);
			mover(tempSenha, senhaArquivo);
		} finally {
			Files.deleteIfExists(tempSenha);
		}
	}

	private char[] lerSenha() {
		if (!Files.isRegularFile(senhaArquivo)) {
			throw new ServicoRestException(500, "HTTPS_CERTIFICADO",
					"Senha do keystore HTTPS não encontrada; gere um novo certificado HTTPS.");
		}
		try {
			String valor = Files.readString(senhaArquivo, StandardCharsets.UTF_8).trim();
			if (valor.isEmpty()) {
				throw new ServicoRestException(500, "HTTPS_CERTIFICADO",
						"Senha do keystore HTTPS está vazia; gere um novo certificado HTTPS.");
			}
			return valor.toCharArray();
		} catch (ServicoRestException e) {
			throw e;
		} catch (IOException e) {
			throw new ServicoRestException(500, "HTTPS_CERTIFICADO",
					"Não foi possível ler a senha do keystore HTTPS.", e);
		}
	}

	private static char[] gerarSenha() {
		byte[] bytes = new byte[24];
		new SecureRandom().nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes).toCharArray();
	}

	private void criarDiretorio() throws IOException {
		Files.createDirectories(diretorio);
		try {
			Files.setPosixFilePermissions(diretorio, PosixFilePermissions.fromString("rwx------"));
		} catch (UnsupportedOperationException | IOException e) {
			log.debug("Permissões POSIX não aplicadas ao diretório {}: {}", diretorio, e.getMessage());
		}
	}

	private static void restringirArquivo(Path arquivo) {
		try {
			Files.setPosixFilePermissions(arquivo, PosixFilePermissions.fromString("rw-------"));
		} catch (UnsupportedOperationException | IOException e) {
			log.debug("Permissões POSIX não aplicadas ao arquivo {}: {}", arquivo, e.getMessage());
		}
	}

	private static void mover(Path origem, Path destino) throws IOException {
		try {
			Files.move(origem, destino, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (AtomicMoveNotSupportedException e) {
			Files.move(origem, destino, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	private static void limpar(char[] segredo) {
		if (segredo != null) {
			java.util.Arrays.fill(segredo, '\0');
		}
	}
}
