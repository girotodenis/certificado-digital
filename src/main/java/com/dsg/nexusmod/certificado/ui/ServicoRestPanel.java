package com.dsg.nexusmod.certificado.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.filechooser.FileNameExtensionFilter;

import com.dsg.nexusmod.certificado.CertificadoContext;
import com.dsg.nexusmod.certificado.certificado.CertificadoManager;
import com.dsg.nexusmod.certificado.servico.HttpsCertificadoInfo;
import com.dsg.nexusmod.certificado.servico.ServicoRestConfig;
import com.dsg.nexusmod.certificado.servico.ServicoRestMemoria;
import com.dsg.nexusmod.certificado.servico.ServicoRestStatistics;
import com.dsg.nexusmod.certificado.servico.ServicoRestStatus;
import com.dsg.nexusmod.certificado.settings.CertificadoSettings;
import com.dsg.nexusmod.certificado.ui.dialogs.PinDialog;
import com.dsg.nexusmod.controller.UiHost;
import com.dsg.nexusmod.ui.TaskNotificationType;

/**
 * Tela de administração do serviço REST: status/uptime, porta, certificado
 * HTTPS, controles de ciclo de vida, segurança e métricas de memória.
 */
public class ServicoRestPanel extends JPanel {

	private static final long serialVersionUID = 1L;

	private final transient CertificadoContext context;
	private transient UiHost host;

	private final JLabel lblEstado = new JLabel("-");
	private final JLabel lblInicio = new JLabel("-");
	private final JLabel lblUptime = new JLabel("-");
	private final JLabel lblUrl = new JLabel("-");
	private final JLabel lblContadores = UiSupport.html("-", 700);
	private final JLabel lblErro = UiSupport.html(" ", 700);
	private final JLabel lblAcao = new JLabel(" ");
	private final JButton btnIniciar = UiSupport.button("Iniciar", this::iniciar);
	private final JButton btnParar = UiSupport.button("Parar", this::parar);
	private final JButton btnReiniciar = UiSupport.button("Reiniciar", this::reiniciar);

	private final JTextField txtHost = new JTextField(18);
	private final JTextField txtPorta = new JTextField(8);
	private final JCheckBox chkHttps = new JCheckBox("HTTPS");
	private final JButton btnAplicarRede = UiSupport.button("Aplicar rede e reiniciar", this::aplicarRede);

	private final JLabel lblCertStatus = new JLabel("-");
	private final JLabel lblCertSubject = new JLabel("-");
	private final JLabel lblCertIssuer = new JLabel("-");
	private final JLabel lblCertValidade = new JLabel("-");
	private final JLabel lblCertDias = new JLabel("-");
	private final JLabel lblCertFingerprint = UiSupport.html("-", 720);
	private final JLabel lblCertSans = UiSupport.html("-", 720);
	private final JLabel lblCertAlgoritmo = new JLabel("-");
	private final JButton btnGerarCert = UiSupport.button("Gerar novo autoassinado",
			this::gerarCertificadoAutoassinado);
	private final JButton btnImportarCert = UiSupport.button("Importar certificado...", this::importarCertificado);
	private final JButton btnAplicarCert = UiSupport.button("Aplicar/Recarregar", this::aplicarCertificado);
	private final JButton btnExportarCert = UiSupport.button("Exportar certificado público...",
			this::exportarCertificado);

	private final JCheckBox chkAutoIniciar = new JCheckBox("Iniciar automaticamente com o plugin");
	private final JPasswordField txtToken = new JPasswordField(26);
	private final JTextField txtOrigens = new JTextField(26);
	private final JTextField txtMaxUpload = new JTextField(6);
	private final JTextField txtTimeout = new JTextField(6);
	private final JCheckBox chkCredencialRequisicao = new JCheckBox(
			"Aceitar senha/PIN no header HTTPS (uso excepcional)");
	private final JTextField txtCertificadoFixo = new JTextField(14);
	private final JTextField txtAliasFixo = new JTextField(14);
	private final JButton btnGerarToken = UiSupport.button("Gerar novo token", this::gerarToken);
	private final JButton btnCopiarToken = UiSupport.button("Copiar token", this::copiarToken);
	private final JButton btnSalvarConfig = UiSupport.button("Salvar configurações", this::salvarConfiguracoes);

	private final JLabel lblMemHeap = new JLabel("-");
	private final JLabel lblMemNonHeap = new JLabel("-");
	private final JLabel lblMemRss = new JLabel("-");
	private final JLabel lblMemThreads = new JLabel("-");
	private final JLabel lblMemCpu = new JLabel("-");
	private final JLabel lblMemJvm = new JLabel("-");
	private final JTextArea areaEventos = new JTextArea(10, 80);

	private final List<SwingWorker<?, ?>> workers = new CopyOnWriteArrayList<>();
	private transient Timer timer;

	public ServicoRestPanel(CertificadoContext context) {
		this(context, false);
	}

	public ServicoRestPanel(CertificadoContext context, boolean embutido) {
		this.context = context;
		if (embutido) {
			setLayout(new BorderLayout());
			setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
		} else {
			UiSupport.configureHeader(this, "Serviço REST",
					"Servidor HTTP(S) local para assinatura e validação de arquivos. Configure porta, "
							+ "certificado HTTPS e acompanhe status, uptime, memória e últimas requisições.");
		}
		JTabbedPane abas = new JTabbedPane();
		abas.addTab("Serviço", criarPainelServico());
		abas.addTab("Certificado HTTPS", criarPainelCertificado());
		abas.addTab("Diagnóstico", criarPainelDiagnostico());
		add(abas, BorderLayout.CENTER);
		carregarConfiguracoes();
		atualizarStatus();
	}

	private JPanel criarPainelServico() {
		JPanel painel = new JPanel(new BorderLayout(0, 10));
		painel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

		JPanel status = new JPanel(new GridBagLayout());
		status.setBorder(BorderFactory.createTitledBorder("Status do serviço"));
		GridBagConstraints gbc = new GridBagConstraints();
		gbc.insets = new Insets(4, 6, 4, 6);
		gbc.anchor = GridBagConstraints.WEST;
		gbc.fill = GridBagConstraints.HORIZONTAL;
		adicionarLinha(status, gbc, 0, "Estado:", lblEstado);
		adicionarLinha(status, gbc, 1, "Iniciado em:", lblInicio);
		adicionarLinha(status, gbc, 2, "Uptime:", lblUptime);
		adicionarLinha(status, gbc, 3, "URL:", lblUrl);
		adicionarLinha(status, gbc, 4, "Contadores:", lblContadores);
		adicionarLinha(status, gbc, 5, " ", lblErro);

		JPanel controles = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
		controles.setBorder(BorderFactory.createTitledBorder("Controle do serviço"));
		controles.add(btnIniciar);
		controles.add(btnParar);
		controles.add(btnReiniciar);

		JPanel rede = new JPanel(new GridBagLayout());
		rede.setBorder(BorderFactory.createTitledBorder("Rede"));
		GridBagConstraints gr = new GridBagConstraints();
		gr.insets = new Insets(4, 6, 4, 6);
		gr.anchor = GridBagConstraints.WEST;
		gr.gridx = 0;
		gr.gridy = 0;
		rede.add(new JLabel("Host/bind:"), gr);
		gr.gridx = 1;
		rede.add(txtHost, gr);
		gr.gridx = 2;
		rede.add(new JLabel("Porta:"), gr);
		gr.gridx = 3;
		rede.add(txtPorta, gr);
		gr.gridx = 4;
		rede.add(chkHttps, gr);
		gr.gridx = 5;
		rede.add(btnAplicarRede, gr);

		JPanel topo = new JPanel(new BorderLayout(0, 8));
		topo.add(status, BorderLayout.NORTH);
		topo.add(controles, BorderLayout.CENTER);
		topo.add(rede, BorderLayout.SOUTH);
		painel.add(topo, BorderLayout.NORTH);
		painel.add(new JScrollPane(criarPainelConfiguracoes()), BorderLayout.CENTER);
		return painel;
	}

	private JPanel criarPainelConfiguracoes() {
		JPanel config = new JPanel(new GridBagLayout());
		config.setBorder(BorderFactory.createTitledBorder(
				"Segurança e configuração (alterações valem ao iniciar/reiniciar)"));
		GridBagConstraints gbc = new GridBagConstraints();
		gbc.insets = new Insets(4, 6, 4, 6);
		gbc.anchor = GridBagConstraints.WEST;
		gbc.fill = GridBagConstraints.HORIZONTAL;

		gbc.gridx = 0;
		gbc.gridy = 0;
		gbc.gridwidth = 3;
		config.add(chkAutoIniciar, gbc);

		gbc.gridwidth = 1;
		gbc.gridy = 1;
		gbc.gridx = 0;
		config.add(new JLabel("Token de API (X-API-Key):"), gbc);
		gbc.gridx = 1;
		gbc.weightx = 1;
		config.add(txtToken, gbc);
		gbc.gridx = 2;
		gbc.weightx = 0;
		JPanel botoesToken = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
		botoesToken.add(btnGerarToken);
		botoesToken.add(btnCopiarToken);
		config.add(botoesToken, gbc);

		gbc.gridx = 0;
		gbc.gridy = 2;
		config.add(new JLabel("Origens CORS permitidas:"), gbc);
		gbc.gridx = 1;
		gbc.gridwidth = 2;
		gbc.weightx = 1;
		config.add(txtOrigens, gbc);

		gbc.gridwidth = 1;
		gbc.gridy = 3;
		gbc.gridx = 0;
		config.add(new JLabel("Tamanho máximo (MB):"), gbc);
		gbc.gridx = 1;
		config.add(txtMaxUpload, gbc);
		gbc.gridx = 2;
		config.add(new JLabel("Timeout (s):"), gbc);
		gbc.gridx = 3;
		config.add(txtTimeout, gbc);

		gbc.gridx = 0;
		gbc.gridy = 4;
		gbc.gridwidth = 4;
		config.add(chkCredencialRequisicao, gbc);

		gbc.gridwidth = 1;
		gbc.gridy = 5;
		gbc.gridx = 0;
		config.add(new JLabel("Certificado fixo do REST:"), gbc);
		gbc.gridx = 1;
		config.add(txtCertificadoFixo, gbc);
		gbc.gridx = 2;
		config.add(new JLabel("Alias:"), gbc);
		gbc.gridx = 3;
		config.add(txtAliasFixo, gbc);

		gbc.gridx = 0;
		gbc.gridy = 6;
		gbc.gridwidth = 4;
		config.add(new JLabel("Vazio em \"Certificado fixo\" usa o certificado padrão/sessão desbloqueada."), gbc);

		gbc.gridy = 7;
		config.add(btnSalvarConfig, gbc);

		gbc.gridy = 8;
		config.add(lblAcao, gbc);
		return config;
	}

	private JPanel criarPainelCertificado() {
		JPanel painel = new JPanel(new BorderLayout(0, 10));
		painel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

		JPanel info = new JPanel(new GridBagLayout());
		info.setBorder(BorderFactory.createTitledBorder("Certificado HTTPS em uso"));
		GridBagConstraints gbc = new GridBagConstraints();
		gbc.insets = new Insets(4, 6, 4, 6);
		gbc.anchor = GridBagConstraints.WEST;
		gbc.fill = GridBagConstraints.HORIZONTAL;
		adicionarLinha(info, gbc, 0, "Situação:", lblCertStatus);
		adicionarLinha(info, gbc, 1, "Subject:", lblCertSubject);
		adicionarLinha(info, gbc, 2, "Emissor:", lblCertIssuer);
		adicionarLinha(info, gbc, 3, "Validade:", lblCertValidade);
		adicionarLinha(info, gbc, 4, "Dias restantes:", lblCertDias);
		adicionarLinha(info, gbc, 5, "Fingerprint SHA-256:", lblCertFingerprint);
		adicionarLinha(info, gbc, 6, "SANs:", lblCertSans);
		adicionarLinha(info, gbc, 7, "Algoritmo da chave:", lblCertAlgoritmo);

		JPanel botoes = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
		botoes.setBorder(BorderFactory.createTitledBorder("Ações"));
		botoes.add(btnGerarCert);
		botoes.add(btnImportarCert);
		botoes.add(btnAplicarCert);
		botoes.add(btnExportarCert);

		painel.add(info, BorderLayout.NORTH);
		painel.add(botoes, BorderLayout.CENTER);
		return painel;
	}

	private JPanel criarPainelDiagnostico() {
		JPanel painel = new JPanel(new BorderLayout(0, 10));
		painel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

		JPanel memoria = new JPanel(new GridBagLayout());
		memoria.setBorder(BorderFactory.createTitledBorder("Consumo de memória e recursos"));
		GridBagConstraints gbc = new GridBagConstraints();
		gbc.insets = new Insets(4, 6, 4, 6);
		gbc.anchor = GridBagConstraints.WEST;
		gbc.fill = GridBagConstraints.HORIZONTAL;
		adicionarLinha(memoria, gbc, 0, "Heap usado/máx:", lblMemHeap);
		adicionarLinha(memoria, gbc, 1, "Non-heap usado:", lblMemNonHeap);
		adicionarLinha(memoria, gbc, 2, "RSS do processo:", lblMemRss);
		adicionarLinha(memoria, gbc, 3, "Threads (ativas/pico):", lblMemThreads);
		adicionarLinha(memoria, gbc, 4, "CPU do processo / carga:", lblMemCpu);
		adicionarLinha(memoria, gbc, 5, "Uptime da JVM:", lblMemJvm);
		adicionarLinha(memoria, gbc, 6, "Nota:",
				UiSupport.html("O plugin compartilha a JVM do NexusMod; os valores são da JVM inteira e não "
						+ "isolam o consumo do serviço REST.", 700));

		areaEventos.setEditable(false);
		areaEventos.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.PLAIN, 12));
		JScrollPane scroll = new JScrollPane(areaEventos);
		scroll.setBorder(BorderFactory.createTitledBorder("Últimas requisições (sem conteúdo/senha)"));

		painel.add(memoria, BorderLayout.NORTH);
		painel.add(scroll, BorderLayout.CENTER);
		return painel;
	}

	private static void adicionarLinha(JPanel painel, GridBagConstraints gbc, int linha, String rotulo,
			JLabel valor) {
		gbc.gridy = linha;
		gbc.gridx = 0;
		gbc.weightx = 0;
		gbc.fill = GridBagConstraints.NONE;
		painel.add(new JLabel(rotulo), gbc);
		gbc.gridx = 1;
		gbc.weightx = 1;
		gbc.fill = GridBagConstraints.HORIZONTAL;
		painel.add(valor, gbc);
	}

	public void ativar(UiHost host) {
		this.host = host;
	}

	public void onShow() {
		iniciarTimer();
		atualizarStatus();
	}

	private void iniciarTimer() {
		if (timer == null) {
			timer = new Timer(1000, e -> atualizarStatus());
			timer.setRepeats(true);
		}
		if (!timer.isRunning()) {
			timer.start();
		}
	}

	public void cancelarTarefas() {
		if (timer != null) {
			timer.stop();
		}
		for (SwingWorker<?, ?> worker : workers) {
			worker.cancel(true);
		}
		workers.clear();
	}

	public void dispose() {
		cancelarTarefas();
		timer = null;
		host = null;
	}

	private void carregarConfiguracoes() {
		CertificadoSettings settings = context.settings();
		txtHost.setText(settings.servicoHost());
		txtPorta.setText(settings.servicoPorta());
		chkHttps.setSelected(settings.isServicoHttps());
		chkAutoIniciar.setSelected(settings.isServicoHabilitado());
		txtToken.setText(settings.servicoToken());
		txtOrigens.setText(settings.servicoOrigens());
		txtMaxUpload.setText(settings.servicoMaxUploadMb());
		txtTimeout.setText(settings.servicoTimeoutSegundos());
		chkCredencialRequisicao.setSelected(settings.isServicoCredencialRequisicao());
		txtCertificadoFixo.setText(settings.servicoCertificado());
		txtAliasFixo.setText(settings.servicoCertificadoAlias());
	}

	private void atualizarStatus() {
		ServicoRestStatus status = context.servicoRest().status();
		boolean rodando = status.rodando();
		lblEstado.setText(status.estado());
		Color cor = rodando ? new Color(0, 128, 0) : (status.erro() != null ? new Color(180, 30, 30) : Color.GRAY);
		lblEstado.setForeground(cor);
		lblInicio.setText(status.iniciadoEm() == null ? "-" : UiSupport.formatarData(status.iniciadoEm()));
		lblUptime.setText(formatarDuracao(status.uptimeMs()));
		lblUrl.setText(status.url() == null || status.url().isBlank() ? "-" : status.url());
		ServicoRestStatistics.Snapshot stats = status.estatisticas();
		if (stats != null) {
			lblContadores.setText("<html><div style='width:700px'>Requisições: " + stats.requisicoes()
					+ " (ativas " + stats.requisicoesAtivas() + ") | Assinaturas: " + stats.assinaturasOk()
					+ " ok / " + stats.assinaturasErro() + " erro | Validações: " + stats.validacoesOk()
					+ " ok / " + stats.validacoesErro() + " erro | Bytes assinados: "
					+ formatarBytes(stats.bytesAssinados()) + "</div></html>");
		}
		lblErro.setText(status.erro() == null || status.erro().isBlank()
				? " "
				: "<html><div style='width:700px'>Último erro: " + escaparHtml(status.erro()) + "</div></html>");
		lblErro.setForeground(new Color(180, 30, 30));
		btnIniciar.setEnabled(!rodando);
		btnParar.setEnabled(rodando);
		btnReiniciar.setEnabled(rodando);
		atualizarCertificado(status.certificadoHttps());
		atualizarMemoria(status.memoria());
		atualizarEventos();
	}

	private void atualizarCertificado(HttpsCertificadoInfo info) {
		if (info == null) {
			lblCertStatus.setText("Nenhum certificado gerado");
			lblCertStatus.setForeground(Color.GRAY);
			lblCertSubject.setText("-");
			lblCertIssuer.setText("-");
			lblCertValidade.setText("-");
			lblCertDias.setText("-");
			lblCertFingerprint.setText("-");
			lblCertSans.setText("-");
			lblCertAlgoritmo.setText("-");
			btnExportarCert.setEnabled(false);
			btnAplicarCert.setEnabled(false);
			return;
		}
		btnExportarCert.setEnabled(true);
		btnAplicarCert.setEnabled(true);
		if (!info.valido()) {
			lblCertStatus.setText("VENCIDO");
			lblCertStatus.setForeground(new Color(180, 30, 30));
			lblCertDias.setText(info.diasRestantes() + " dias");
		} else if (info.expirando()) {
			lblCertStatus.setText("Expirando");
			lblCertStatus.setForeground(new Color(170, 110, 0));
			lblCertDias.setText(info.diasRestantes() + " dias (renove em breve)");
		} else {
			lblCertStatus.setText("Válido");
			lblCertStatus.setForeground(new Color(0, 128, 0));
			lblCertDias.setText(info.diasRestantes() + " dias");
		}
		lblCertSubject.setText(info.subject());
		lblCertIssuer.setText(info.issuer());
		lblCertValidade.setText(UiSupport.formatarData(info.validoDe()) + " até "
				+ UiSupport.formatarData(info.validoAte()));
		lblCertFingerprint.setText("<html><div style='width:720px'>" + escaparHtml(info.fingerprintSha256())
				+ "</div></html>");
		lblCertSans.setText("<html><div style='width:720px'>"
				+ escaparHtml(String.join(", ", info.sans())) + "</div></html>");
		lblCertAlgoritmo.setText(info.algoritmoChave());
	}

	private void atualizarMemoria(ServicoRestMemoria.MemoriaInfo memoria) {
		if (memoria == null) {
			return;
		}
		String max = memoria.heapMaxBytes() > 0 ? formatarBytes(memoria.heapMaxBytes()) : "indefinido";
		lblMemHeap.setText(formatarBytes(memoria.heapUsadoBytes()) + " / " + max);
		lblMemNonHeap.setText(formatarBytes(memoria.nonHeapUsadoBytes()));
		lblMemRss.setText(memoria.rssBytes() > 0 ? formatarBytes(memoria.rssBytes()) : "indisponível");
		lblMemThreads.setText(memoria.threadsAtivas() + " / " + memoria.threadsPico());
		lblMemCpu.setText(String.format("%.1f%% / %.2f", memoria.cpuProcesso() * 100,
				memoria.loadSistema()));
		lblMemJvm.setText(formatarDuracao(memoria.jvmUptimeMs()));
	}

	private void atualizarEventos() {
		List<ServicoRestStatistics.Evento> eventos = context.servicoRest().eventos();
		if (eventos.isEmpty()) {
			areaEventos.setText("(sem eventos)");
			return;
		}
		StringBuilder sb = new StringBuilder();
		for (ServicoRestStatistics.Evento evento : eventos) {
			sb.append(evento.horario()).append("  ")
					.append(evento.metodo()).append(' ')
					.append(evento.rota()).append(" -> ")
					.append(evento.status()).append(" (")
					.append(evento.duracaoMs()).append(" ms)\n");
		}
		areaEventos.setText(sb.toString());
		areaEventos.setCaretPosition(0);
	}

	private void iniciar() {
		executar("Iniciando serviço REST...", () -> {
			context.servicoRest().iniciar();
			return null;
		}, "Serviço REST iniciado.");
	}

	private void parar() {
		executar("Parando serviço REST...", () -> {
			context.servicoRest().parar();
			return null;
		}, "Serviço REST parado.");
	}

	private void reiniciar() {
		executar("Reiniciando serviço REST...", () -> {
			context.servicoRest().reiniciar();
			return null;
		}, "Serviço REST reiniciado.");
	}

	private void aplicarRede() {
		String host = txtHost.getText() == null ? "" : txtHost.getText().trim();
		if (host.isEmpty()) {
			UiSupport.mostrarErro(this, "Informe o host/bind do serviço.");
			return;
		}
		int porta;
		try {
			porta = Integer.parseInt(txtPorta.getText().trim());
		} catch (RuntimeException e) {
			UiSupport.mostrarErro(this, "Porta inválida: use um número entre 1024 e 65535.");
			return;
		}
		if (porta < 1024 || porta > 65535) {
			UiSupport.mostrarErro(this, "Porta inválida: use um número entre 1024 e 65535.");
			return;
		}
		if (!chkHttps.isSelected() && !ServicoRestConfig.isLoopback(host)) {
			UiSupport.mostrarErro(this, "HTTPS é obrigatório quando o serviço não está restrito ao loopback.");
			return;
		}
		CertificadoSettings settings = context.settings();
		settings.definirServicoHost(host);
		settings.definirServicoPorta(String.valueOf(porta));
		settings.definirServicoHttps(chkHttps.isSelected());
		if (context.servicoRest().isRodando()) {
			executar("Aplicando host/porta e reiniciando...", () -> {
				context.servicoRest().reiniciar();
				return null;
			}, "Rede do serviço REST atualizada.");
		} else {
			lblAcao.setText("Rede salva. Inicie o serviço para aplicar.");
			atualizarStatus();
		}
	}

	private void salvarConfiguracoes() {
		int maxMb;
		int timeout;
		try {
			maxMb = Integer.parseInt(txtMaxUpload.getText().trim());
			timeout = Integer.parseInt(txtTimeout.getText().trim());
		} catch (RuntimeException e) {
			UiSupport.mostrarErro(this, "Informe números válidos para tamanho máximo (MB) e timeout (s).");
			return;
		}
		if (maxMb < 1 || maxMb > 10240) {
			UiSupport.mostrarErro(this, "Tamanho máximo inválido: use 1 a 10240 MB.");
			return;
		}
		if (timeout < 1 || timeout > 3600) {
			UiSupport.mostrarErro(this, "Timeout inválido: use 1 a 3600 segundos.");
			return;
		}
		char[] tokenChars = txtToken.getPassword();
		String token = new String(tokenChars);
		Arrays.fill(tokenChars, '\0');
		CertificadoSettings settings = context.settings();
		settings.definirServicoHabilitado(chkAutoIniciar.isSelected());
		settings.definirServicoToken(token.trim());
		settings.definirServicoOrigens(txtOrigens.getText().trim());
		settings.definirServicoMaxUploadMb(String.valueOf(maxMb));
		settings.definirServicoTimeoutSegundos(String.valueOf(timeout));
		settings.definirServicoCredencialRequisicao(chkCredencialRequisicao.isSelected());
		settings.definirServicoCertificado(txtCertificadoFixo.getText().trim(),
				txtAliasFixo.getText().trim());
		lblAcao.setText("Configurações salvas. Reinicie o serviço para aplicar alterações de segurança.");
		UiSupport.notificar(host, "Configurações do serviço REST salvas.", TaskNotificationType.SUCCESS);
		atualizarStatus();
	}

	private void gerarToken() {
		byte[] bytes = new byte[32];
		new SecureRandom().nextBytes(bytes);
		String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		txtToken.setText(token);
		lblAcao.setText("Novo token gerado. Clique em Salvar configurações para aplicar.");
	}

	private void copiarToken() {
		char[] tokenChars = txtToken.getPassword();
		String token = new String(tokenChars);
		Arrays.fill(tokenChars, '\0');
		if (token.isBlank()) {
			UiSupport.mostrarErro(this, "Nenhum token configurado.");
			return;
		}
		try {
			if (GraphicsEnvironment.isHeadless()) {
				return;
			}
			Toolkit.getDefaultToolkit().getSystemClipboard()
					.setContents(new StringSelection(token), null);
			lblAcao.setText("Token copiado para a área de transferência.");
		} catch (RuntimeException e) {
			UiSupport.mostrarErro(this, "Não foi possível copiar o token.");
		}
	}

	private void gerarCertificadoAutoassinado() {
		executar("Gerando certificado HTTPS autoassinado...", () -> {
			context.servicoRest().gerarCertificadoHttps(365);
			return null;
		}, "Certificado HTTPS autoassinado gerado.");
	}

	private void importarCertificado() {
		JFileChooser chooser = new JFileChooser();
		chooser.setDialogTitle("Selecionar certificado HTTPS");
		chooser.setFileFilter(new FileNameExtensionFilter("Keystores PKCS#12/JKS (*.p12, *.pfx, *.jks)",
				"p12", "pfx", "jks"));
		if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		Path arquivo = chooser.getSelectedFile().toPath();
		char[] senha = PinDialog.solicitarCredencial(this, "Senha do certificado HTTPS",
				"Informe a senha do arquivo " + arquivo.getFileName() + ":");
		if (senha == null) {
			return;
		}
		char[] senhaWorker = senha.clone();
		CertificadoManager.limpar(senha);
		executar("Importando certificado HTTPS...", () -> {
			try {
				context.servicoRest().importarCertificadoHttps(arquivo, senhaWorker);
				return null;
			} finally {
				CertificadoManager.limpar(senhaWorker);
			}
		}, "Certificado HTTPS importado.");
	}

	private void aplicarCertificado() {
		executar("Aplicando certificado HTTPS...", () -> {
			context.servicoRest().aplicarCertificadoHttps();
			return null;
		}, "Certificado HTTPS aplicado.");
	}

	private void exportarCertificado() {
		JFileChooser chooser = new JFileChooser();
		chooser.setDialogTitle("Exportar certificado público");
		chooser.setSelectedFile(new java.io.File("certificado-https.pem"));
		if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		Path destino = chooser.getSelectedFile().toPath();
		executar("Exportando certificado público...", () -> {
			String pem = context.servicoRest().exportarCertificadoHttpsPem();
			try {
				Files.writeString(destino, pem, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
						StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
			} catch (IOException e) {
				throw new IllegalStateException("Não foi possível gravar o arquivo: " + e.getMessage(), e);
			}
			return null;
		}, "Certificado público exportado.");
	}

	private void executar(String mensagem, Callable<Void> tarefa, String sucesso) {
		lblAcao.setText(mensagem);
		btnIniciar.setEnabled(false);
		btnParar.setEnabled(false);
		btnReiniciar.setEnabled(false);
		SwingWorker<Void, Void> worker = new SwingWorker<>() {
			@Override
			protected Void doInBackground() throws Exception {
				tarefa.call();
				return null;
			}

			@Override
			protected void done() {
				workers.remove(this);
				try {
					get();
					lblAcao.setText(sucesso);
					UiSupport.notificar(host, sucesso, TaskNotificationType.SUCCESS);
				} catch (CancellationException e) {
					lblAcao.setText("Operação cancelada.");
				} catch (ExecutionException e) {
					Throwable causa = e.getCause() == null ? e : e.getCause();
					String texto = UiSupport.mensagemErro(causa);
					lblAcao.setText("Falha: " + texto);
					UiSupport.mostrarErro(ServicoRestPanel.this, texto);
					UiSupport.notificar(host, "Falha no serviço REST: " + texto, TaskNotificationType.ERROR);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
				atualizarStatus();
			}
		};
		workers.add(worker);
		worker.execute();
	}

	private static String formatarBytes(long bytes) {
		if (bytes <= 0) {
			return "0 B";
		}
		String[] unidades = { "B", "KB", "MB", "GB", "TB" };
		double valor = bytes;
		int indice = 0;
		while (valor >= 1024 && indice < unidades.length - 1) {
			valor /= 1024;
			indice++;
		}
		return String.format("%.1f %s", valor, unidades[indice]);
	}

	private static String formatarDuracao(long milissegundos) {
		if (milissegundos <= 0) {
			return "0s";
		}
		long segundos = milissegundos / 1000;
		long dias = segundos / 86400;
		long horas = (segundos % 86400) / 3600;
		long minutos = (segundos % 3600) / 60;
		long segs = segundos % 60;
		StringBuilder sb = new StringBuilder();
		if (dias > 0) {
			sb.append(dias).append("d ");
		}
		if (horas > 0 || dias > 0) {
			sb.append(horas).append("h ");
		}
		sb.append(minutos).append("m ").append(segs).append("s");
		return sb.toString();
	}

	private static String escaparHtml(String texto) {
		if (texto == null) {
			return "";
		}
		return texto.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}
}
