package com.dsg.nexusmod.certificado.ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;

import com.dsg.nexusmod.certificado.CertificadoContext;
import com.dsg.nexusmod.certificado.api.CertificadoInfo;
import com.dsg.nexusmod.certificado.certificado.CertificadoListado;
import com.dsg.nexusmod.certificado.certificado.SelecaoCertificado;
import com.dsg.nexusmod.certificado.certificado.SelecaoModel;
import com.dsg.nexusmod.certificado.driver.A1Registro;
import com.dsg.nexusmod.certificado.driver.DriverA3;
import com.dsg.nexusmod.certificado.ui.dialogs.PinDialog;
import com.dsg.nexusmod.controller.UiHost;
import com.dsg.nexusmod.ui.TaskNotificationType;

/**
 * Aba Dispositivos/Certificados: cartão do certificado selecionado, gestão de
 * arquivos A1 e drivers PKCS#11.
 */
public class SelecaoCertificadoPanel extends JPanel {

	private static final long serialVersionUID = 1L;

	private final transient CertificadoContext context;
	private final transient SelecaoModel selecaoModel;
	private transient UiHost host;

	private final DefaultTableModel modeloA1 = new DefaultTableModel(
			new Object[] { "Nome", "Tipo", "Importado em" }, 0) {
		private static final long serialVersionUID = 1L;

		@Override
		public boolean isCellEditable(int row, int column) {
			return false;
		}
	};
	private final DefaultTableModel modeloDrivers = new DefaultTableModel(
			new Object[] { "Padrão", "Nome", "Caminho" }, 0) {
		private static final long serialVersionUID = 1L;

		@Override
		public boolean isCellEditable(int row, int column) {
			return false;
		}
	};
	private final JTable tabelaA1 = new JTable(modeloA1);
	private final JTable tabelaDrivers = new JTable(modeloDrivers);
	private final List<A1Registro> registrosA1 = new ArrayList<>();
	private final List<DriverA3> drivers = new ArrayList<>();
	private final List<SwingWorker<?, ?>> workers = new CopyOnWriteArrayList<>();
	private char[] credencialPadraoPendente;

	private final JLabel lblTitular = new JLabel("-");
	private final JLabel lblEmissor = new JLabel("-");
	private final JLabel lblValido = new JLabel("-");
	private final JLabel lblValidade = new JLabel("-");
	private final JLabel lblPessoa = new JLabel("-");
	private final JLabel lblSerial = new JLabel("-");
	private final JLabel lblOrigem = new JLabel("-");
	private final JLabel lblPadrao = new JLabel("-");
	private final JLabel status = new JLabel(" ");
	private final Consumer<SelecaoCertificado> sessaoListener;
	private final Consumer<SelecaoCertificado> modelListener = selecao -> SwingUtilities.invokeLater(this::atualizarCartao);

	private boolean descobertaInicialFeita;

	public SelecaoCertificadoPanel(CertificadoContext context, SelecaoModel selecaoModel) {
		this.context = context;
		this.selecaoModel = selecaoModel;
		this.sessaoListener = selecao -> SwingUtilities.invokeLater(() -> {
			if (selecao != null && !Objects.equals(selecao, this.selecaoModel.get())) {
				this.selecaoModel.set(selecao);
			}
			atualizarCartao();
		});
		setLayout(new BorderLayout(0, 12));

		add(criarCartao(), BorderLayout.NORTH);
		add(criarListas(), BorderLayout.CENTER);
		add(status, BorderLayout.SOUTH);

		selecaoModel.addListener(modelListener);
		context.sessaoCertificado().selecaoAtual().ifPresent(selecaoModel::set);
		context.sessaoCertificado().adicionarListener(sessaoListener);
		atualizarCartao();
	}

	private JPanel criarCartao() {
		JPanel card = new JPanel(new GridBagLayout());
		card.setBorder(BorderFactory.createCompoundBorder(
				BorderFactory.createTitledBorder("Certificado selecionado"),
				BorderFactory.createEmptyBorder(8, 10, 8, 10)));
		int linha = 0;
		adicionarLinha(card, "Emitido para", lblTitular, linha++);
		adicionarLinha(card, "Emitido por", lblEmissor, linha++);
		adicionarLinha(card, "Válido", lblValido, linha++);
		adicionarLinha(card, "Validade", lblValidade, linha++);
		adicionarLinha(card, "Pessoa", lblPessoa, linha++);
		adicionarLinha(card, "Serial", lblSerial, linha++);
		adicionarLinha(card, "Origem", lblOrigem, linha++);
		adicionarLinha(card, "Padrão", lblPadrao, linha++);
		JPanel botoes = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
		botoes.add(UiSupport.button("Definir como padrão", this::definirPadrao));
		botoes.add(UiSupport.button("Remover padrão", this::removerPadrao));
		botoes.add(UiSupport.button("Limpar seleção", () -> {
			selecaoModel.set(null);
			setStatus("Seleção de certificado removida.");
		}));
		GridBagConstraints gbc = new GridBagConstraints();
		gbc.gridx = 1;
		gbc.gridy = linha;
		gbc.anchor = GridBagConstraints.WEST;
		gbc.insets = new Insets(6, 8, 0, 0);
		card.add(botoes, gbc);
		return card;
	}

	private static void adicionarLinha(JPanel panel, String rotulo, JLabel valor, int linha) {
		GridBagConstraints gbc = new GridBagConstraints();
		gbc.gridx = 0;
		gbc.gridy = linha;
		gbc.anchor = GridBagConstraints.WEST;
		gbc.insets = new Insets(2, 0, 2, 8);
		panel.add(new JLabel(rotulo + ":"), gbc);
		gbc.gridx = 1;
		gbc.weightx = 1;
		gbc.fill = GridBagConstraints.HORIZONTAL;
		panel.add(valor, gbc);
	}

	private JPanel criarListas() {
		JPanel listas = new JPanel(new GridLayout(1, 2, 12, 0));

		JPanel painelA1 = new JPanel(new BorderLayout(0, 6));
		painelA1.add(UiSupport.sectionTitle("Certificados A1 importados"), BorderLayout.NORTH);
		tabelaA1.setFillsViewportHeight(true);
		painelA1.add(new JScrollPane(tabelaA1), BorderLayout.CENTER);
		JPanel botoesA1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
		botoesA1.add(UiSupport.button("Importar A1...", this::importarA1));
		JButton selecionarA1 = UiSupport.button("Selecionar", this::selecionarA1);
		botoesA1.add(selecionarA1);
		botoesA1.add(UiSupport.button("Remover", this::removerA1));
		painelA1.add(botoesA1, BorderLayout.SOUTH);
		tabelaA1.addMouseListener(new MouseAdapter() {
			@Override
			public void mouseClicked(MouseEvent e) {
				if (e.getClickCount() == 2) {
					selecionarA1();
				}
			}
		});

		JPanel painelDrivers = new JPanel(new BorderLayout(0, 6));
		painelDrivers.add(UiSupport.sectionTitle("Drivers PKCS#11 (A3)"), BorderLayout.NORTH);
		tabelaDrivers.setFillsViewportHeight(true);
		painelDrivers.add(new JScrollPane(tabelaDrivers), BorderLayout.CENTER);
		JPanel botoesDrivers = new JPanel(new GridLayout(0, 2, 6, 4));
		botoesDrivers.add(UiSupport.button("Descobrir", this::descobrirDrivers));
		botoesDrivers.add(UiSupport.button("Adicionar caminho...", this::adicionarDriver));
		botoesDrivers.add(UiSupport.button("Definir padrão", this::definirDriverPadrao));
		botoesDrivers.add(UiSupport.button("Remover", this::removerDriver));
		botoesDrivers.add(UiSupport.button("Usar token com este driver", this::selecionarA3));
		if (CertificadoContext.isWindows()) {
			botoesDrivers.add(UiSupport.button("Usar Windows-MY", this::selecionarWindowsMy));
		}
		painelDrivers.add(botoesDrivers, BorderLayout.SOUTH);
		tabelaDrivers.addMouseListener(new MouseAdapter() {
			@Override
			public void mouseClicked(MouseEvent e) {
				if (e.getClickCount() == 2) {
					selecionarA3();
				}
			}
		});

		listas.add(painelA1);
		listas.add(painelDrivers);
		return listas;
	}

	void onShow() {
		atualizarListas();
		atualizarCartao();
		if (!descobertaInicialFeita) {
			descobertaInicialFeita = true;
			if (context.settings().isDescobertaAutomatica() && !GraphicsEnvironment.isHeadless()) {
				executar("Descobrindo bibliotecas PKCS#11 conhecidas...",
						() -> context.driverService().descobrirAutomaticamente(),
						quantidade -> {
							atualizarListas();
							if (quantidade != null && quantidade > 0) {
								setStatus(quantidade + " driver(s) PKCS#11 encontrado(s) e cadastrado(s).");
							}
						});
			}
		}
	}

	void ativar(UiHost host) {
		this.host = host;
	}

	void atualizarListas() {
		try {
			registrosA1.clear();
			modeloA1.setRowCount(0);
			for (A1Registro registro : context.a1Service().listar()) {
				registrosA1.add(registro);
				modeloA1.addRow(new Object[] { registro.nome(), registro.tipo(),
						UiSupport.formatarData(registro.criadoEm()) });
			}
		} catch (RuntimeException e) {
			falhar(UiSupport.mensagemErro(e));
		}
		try {
			drivers.clear();
			modeloDrivers.setRowCount(0);
			for (DriverA3 driver : context.driverService().todos()) {
				drivers.add(driver);
				modeloDrivers.addRow(new Object[] { driver.padrao() ? "Sim" : "",
						driver.nome(), driver.libraryPath() });
			}
		} catch (RuntimeException e) {
			falhar(UiSupport.mensagemErro(e));
		}
	}

	private void atualizarCartao() {
		SelecaoCertificado selecao = selecaoModel.get();
		lblPadrao.setText(selecao == null ? "-"
				: (context.sessaoCertificado().ehPadrao(selecao) ? "Sim" : "Não"));
		if (selecao == null) {
			lblTitular.setText("Nenhum certificado selecionado.");
			lblEmissor.setText("-");
			lblValido.setText("-");
			lblValidade.setText("-");
			lblPessoa.setText("-");
			lblSerial.setText("-");
			lblOrigem.setText("-");
			return;
		}
		CertificadoInfo info = selecao.snapshot();
		lblOrigem.setText(selecao.rotulo());
		if (info == null) {
			lblTitular.setText("-");
			lblEmissor.setText("-");
			lblValido.setText("-");
			lblValidade.setText("-");
			lblPessoa.setText("-");
			lblSerial.setText("-");
			return;
		}
		lblTitular.setText(info.titular());
		lblEmissor.setText(info.emissor());
		lblValido.setText(info.valido() ? "Sim" : "Não");
		lblValidade.setText("de " + UiSupport.formatarData(info.validoDe())
				+ " até " + UiSupport.formatarData(info.validoAte()));
		lblPessoa.setText(UiSupport.descricaoPessoa(info));
		lblSerial.setText(info.serial());
	}

	private void importarA1() {
		if (GraphicsEnvironment.isHeadless()) {
			return;
		}
		JFileChooser chooser = new JFileChooser();
		chooser.setDialogTitle("Selecionar certificado A1 (PKCS#12 ou JKS)");
		chooser.setFileFilter(new FileNameExtensionFilter(
				"Certificados A1 (*.p12, *.pfx, *.jks)", "p12", "pfx", "jks"));
		if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		Path origem = chooser.getSelectedFile().toPath();
		String nome = JOptionPane.showInputDialog(this,
				"Nome amigável para o certificado A1:", origem.getFileName().toString());
		if (nome == null) {
			return;
		}
		executar("Importando certificado A1...",
				() -> context.a1Service().importar(origem, nome),
				registro -> {
					atualizarListas();
					setStatus("Certificado A1 \"" + registro.nome() + "\" importado.");
					UiSupport.notificar(host, "Certificado A1 importado.", TaskNotificationType.SUCCESS);
				});
	}

	private void selecionarA1() {
		A1Registro registro = registroSelecionadoA1();
		if (registro == null) {
			setStatus("Selecione um certificado A1 na lista.");
			return;
		}
		char[] senha = credencialParaAcesso("a1:" + registro.id(), "Senha do certificado A1",
				"Informe a senha do certificado A1 \"" + registro.nome() + "\":");
		if (senha == null) {
			setStatus("Operação cancelada.");
			return;
		}
		char[] paraListagem = senha.clone();
		executar("Abrindo certificado A1...",
				() -> context.certificadoManager().listarA1(registro, paraListagem),
				lista -> escolherCertificadoListado("Selecionar certificado A1", lista,
						item -> SelecaoCertificado.a1(registro, item.alias(), item.info()),
						"Certificado A1 selecionado e definido como padrão.", senha),
				() -> {
					Arrays.fill(senha, '\0');
					Arrays.fill(paraListagem, '\0');
				});
	}

	private void selecionarA3() {
		DriverA3 driver = driverSelecionado();
		if (driver == null) {
			setStatus("Selecione um driver PKCS#11 na lista.");
			return;
		}
		char[] pin = credencialParaAcesso("a3:" + driver.id(), "PIN do token A3",
				"Informe o PIN do token A3 usando o driver \"" + driver.nome() + "\":");
		if (pin == null) {
			setStatus("Operação cancelada.");
			return;
		}
		char[] paraListagem = pin.clone();
		executar("Lendo certificados do token A3...",
				() -> context.certificadoManager().listarA3(driver, paraListagem),
				lista -> escolherCertificadoListado("Selecionar certificado A3", lista,
						item -> SelecaoCertificado.pkcs11(driver, item.alias(), item.info()),
						"Certificado A3 selecionado e definido como padrão.", pin),
				() -> {
					Arrays.fill(pin, '\0');
					Arrays.fill(paraListagem, '\0');
				});
	}

	private char[] credencialParaAcesso(String idApi, String titulo, String mensagem) {
		char[] cache = context.sessaoCertificado().credencialParaId(idApi);
		if (cache != null) {
			return cache;
		}
		if (GraphicsEnvironment.isHeadless()) {
			return null;
		}
		return PinDialog.solicitarCredencial(this, titulo, mensagem);
	}

	private void selecionarWindowsMy() {
		if (GraphicsEnvironment.isHeadless()) {
			return;
		}
		executar("Lendo certificados do Windows-MY...",
				() -> context.certificadoManager().listarWindowsMy(),
				lista -> escolherCertificadoListado("Selecionar certificado do Windows", lista,
						item -> SelecaoCertificado.windowsMy(item.alias(), item.info()),
						"Certificado do Windows selecionado e definido como padrão.", null));
	}

	private void escolherCertificadoListado(String titulo, List<CertificadoListado> lista,
			java.util.function.Function<CertificadoListado, SelecaoCertificado> criador, String mensagemSucesso,
			char[] credencial) {
		if (lista == null || lista.isEmpty()) {
			falhar("Nenhum certificado com chave privada disponível foi encontrado no dispositivo.");
			return;
		}
		String alias = PinDialog.selecionarCertificado(this, titulo, lista);
		if (alias == null) {
			setStatus("Seleção cancelada.");
			return;
		}
		CertificadoListado escolhido = lista.stream()
				.filter(item -> Objects.equals(item.alias(), alias))
				.findFirst()
				.orElse(lista.get(0));
		SelecaoCertificado selecionada = criador.apply(escolhido);
		selecaoModel.set(selecionada);
		context.sessaoCertificado().ativarSelecaoAutenticada(selecionada, credencial);
		setStatus(mensagemSucesso);
		UiSupport.notificar(host, mensagemSucesso, TaskNotificationType.SUCCESS);
	}

	private void definirPadrao() {
		SelecaoCertificado selecao = selecaoModel.get();
		if (selecao == null) {
			setStatus("Selecione um certificado para definir como padrão.");
			return;
		}
		char[] credencial = context.sessaoCertificado().credencialPara(selecao);
		if (credencial == null && selecao.origem() != SelecaoCertificado.Origem.WINDOWS_MY) {
			if (GraphicsEnvironment.isHeadless()) {
				return;
			}
			String titulo = selecao.origem() == SelecaoCertificado.Origem.A1
					? "Senha do certificado padrão"
					: "PIN do token padrão";
			String mensagem = selecao.origem() == SelecaoCertificado.Origem.A1
					? "Informe a senha do certificado A1 para defini-lo como padrão:"
					: "Informe o PIN do token A3 para defini-lo como padrão:";
			credencial = PinDialog.solicitarCredencial(this, titulo, mensagem);
			if (credencial == null) {
				setStatus("Operação cancelada.");
				return;
			}
		}
		final char[] credencialFinal = credencial;
		credencialPadraoPendente = credencialFinal;
		executar("Definindo certificado padrão...",
				() -> {
					try {
						context.sessaoCertificado().definirPadrao(selecao, credencialFinal);
						return context.sessaoCertificado().selecaoAtual().orElse(selecao);
					} finally {
						if (credencialFinal != null) {
							Arrays.fill(credencialFinal, '\0');
						}
						if (credencialPadraoPendente == credencialFinal) {
							credencialPadraoPendente = null;
						}
					}
				},
				definido -> {
					selecaoModel.set(definido);
					atualizarCartao();
					setStatus("Certificado \"" + definido.rotulo() + "\" definido como padrão.");
					UiSupport.notificar(host, "Certificado padrão definido.", TaskNotificationType.SUCCESS);
				});
	}

	private void removerPadrao() {
		if (!context.sessaoCertificado().temPadraoConfigurado()) {
			setStatus("Nenhum certificado padrão definido.");
			return;
		}
		context.sessaoCertificado().removerPadrao();
		atualizarCartao();
		setStatus("Certificado padrão removido.");
	}

	private void removerA1() {
		A1Registro registro = registroSelecionadoA1();
		if (registro == null) {
			setStatus("Selecione um certificado A1 na lista.");
			return;
		}
		if (!confirmar("Remover o certificado A1 \"" + registro.nome() + "\" e seu arquivo gerenciado?")) {
			return;
		}
		executar("Removendo certificado A1...",
				() -> {
					context.a1Service().remover(registro.id());
					return registro;
				},
				removido -> {
					context.sessaoCertificado().removerPadraoSeId("a1:" + removido.id());
					SelecaoCertificado atual = selecaoModel.get();
					if (atual != null && atual.origem() == SelecaoCertificado.Origem.A1
							&& atual.referenciaId() == removido.id()) {
						selecaoModel.set(null);
					}
					atualizarListas();
					setStatus("Certificado A1 removido.");
				});
	}

	private void adicionarDriver() {
		if (GraphicsEnvironment.isHeadless()) {
			return;
		}
		JFileChooser chooser = new JFileChooser();
		chooser.setDialogTitle("Selecionar biblioteca PKCS#11");
		if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		Path caminho = chooser.getSelectedFile().toPath();
		executar("Cadastrando driver PKCS#11...",
				() -> context.driverService().adicionar(null, caminho.toString()),
				driver -> {
					atualizarListas();
					setStatus("Driver PKCS#11 \"" + driver.nome() + "\" cadastrado.");
				});
	}

	private void descobrirDrivers() {
		executar("Descobrindo bibliotecas PKCS#11 conhecidas...",
				() -> context.driverService().descobrirManualmente(),
				quantidade -> {
					atualizarListas();
					setStatus(quantidade == null || quantidade == 0
							? "Nenhum novo driver PKCS#11 encontrado."
							: quantidade + " driver(s) PKCS#11 cadastrado(s).");
				});
	}

	private void definirDriverPadrao() {
		DriverA3 driver = driverSelecionado();
		if (driver == null) {
			setStatus("Selecione um driver PKCS#11 na lista.");
			return;
		}
		executar("Definindo driver padrão...",
				() -> {
					context.driverService().definirPadrao(driver);
					return driver;
				},
				definido -> {
					atualizarListas();
					setStatus("Driver \"" + definido.nome() + "\" definido como padrão.");
				});
	}

	private void removerDriver() {
		DriverA3 driver = driverSelecionado();
		if (driver == null) {
			setStatus("Selecione um driver PKCS#11 na lista.");
			return;
		}
		if (!confirmar("Remover o driver PKCS#11 \"" + driver.nome() + "\"?")) {
			return;
		}
		executar("Removendo driver PKCS#11...",
				() -> {
					context.driverService().remover(driver);
					return driver;
				},
				removido -> {
					context.sessaoCertificado().removerPadraoSeId("a3:" + removido.id());
					SelecaoCertificado atual = selecaoModel.get();
					if (atual != null && atual.origem() == SelecaoCertificado.Origem.PKCS11
							&& atual.referenciaId() == removido.id()) {
						selecaoModel.set(null);
					}
					atualizarListas();
					setStatus("Driver PKCS#11 removido.");
				});
	}

	private A1Registro registroSelecionadoA1() {
		int row = tabelaA1.getSelectedRow();
		if (row < 0 || row >= registrosA1.size()) {
			return null;
		}
		return registrosA1.get(row);
	}

	private DriverA3 driverSelecionado() {
		int row = tabelaDrivers.getSelectedRow();
		if (row < 0 || row >= drivers.size()) {
			return null;
		}
		return drivers.get(row);
	}

	private boolean confirmar(String mensagem) {
		if (GraphicsEnvironment.isHeadless()) {
			return true;
		}
		return JOptionPane.showConfirmDialog(this, mensagem, "Certificado Digital",
				JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
	}

	private <T> void executar(String descricao, Callable<T> tarefa, Consumer<T> aoConcluir) {
		executar(descricao, tarefa, aoConcluir, null);
	}

	private <T> void executar(String descricao, Callable<T> tarefa, Consumer<T> aoConcluir,
			Runnable aoFinalizar) {
		setStatus(descricao);
		SwingWorker<T, Void> worker = new SwingWorker<>() {
			@Override
			protected T doInBackground() throws Exception {
				return tarefa.call();
			}

			@Override
			protected void done() {
				workers.remove(this);
				try {
					try {
						aoConcluir.accept(get());
					} catch (CancellationException e) {
						setStatus("Operação cancelada.");
					} catch (InterruptedException e) {
						Thread.currentThread().interrupt();
						setStatus("Operação interrompida.");
					} catch (ExecutionException e) {
						falhar(UiSupport.mensagemErro(e.getCause()));
					} catch (RuntimeException e) {
						falhar(UiSupport.mensagemErro(e));
					}
				} finally {
					if (aoFinalizar != null) {
						aoFinalizar.run();
					}
				}
			}
		};
		workers.add(worker);
		worker.execute();
	}

	private void falhar(String mensagem) {
		setStatus("Erro: " + mensagem);
		UiSupport.notificar(host, mensagem, TaskNotificationType.ERROR);
	}

	private void setStatus(String mensagem) {
		Runnable update = () -> status.setText(mensagem == null ? " " : mensagem);
		if (SwingUtilities.isEventDispatchThread()) {
			update.run();
		} else {
			SwingUtilities.invokeLater(update);
		}
	}

	void cancelarTarefas() {
		for (SwingWorker<?, ?> worker : workers) {
			worker.cancel(true);
		}
		workers.clear();
		if (credencialPadraoPendente != null) {
			Arrays.fill(credencialPadraoPendente, '\0');
			credencialPadraoPendente = null;
		}
	}

	void dispose() {
		cancelarTarefas();
		selecaoModel.removeListener(modelListener);
		context.sessaoCertificado().removerListener(sessaoListener);
		host = null;
	}
}
