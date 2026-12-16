package com.dsg.nexusmod.certificado.ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;

import com.dsg.nexusmod.certificado.CertificadoContext;
import com.dsg.nexusmod.certificado.api.ResultadoValidacao;
import com.dsg.nexusmod.certificado.api.TipoAssinatura;
import com.dsg.nexusmod.certificado.json.JsonWriter;
import com.dsg.nexusmod.controller.UiHost;
import com.dsg.nexusmod.ui.TaskNotificationType;

/**
 * Aba Validar assinatura: validação de CMS anexado (.p7m) ou destacado
 * (arquivo original + .p7s).
 */
public class ValidacaoPanel extends JPanel {

	private static final long serialVersionUID = 1L;

	private final transient CertificadoContext context;
	private transient UiHost host;

	private final JRadioButton rbAnexada = new JRadioButton("Assinatura anexada (.p7m)", true);
	private final JRadioButton rbDestacada = new JRadioButton("Assinatura destacada (original + .p7s)");
	private final JTextField txtAnexada = new JTextField(36);
	private final JTextField txtOriginal = new JTextField(36);
	private final JTextField txtDestacada = new JTextField(36);
	private final JButton btnEscolherAnexada = UiSupport.button("Escolher .p7m...", () -> escolherArquivo(0));
	private final JButton btnEscolherOriginal = UiSupport.button("Escolher original...", () -> escolherArquivo(1));
	private final JButton btnEscolherDestacada = UiSupport.button("Escolher .p7s...", () -> escolherArquivo(2));
	private final JButton btnValidar = UiSupport.button("Validar assinatura", this::validar);
	private final JButton btnSalvarJson = UiSupport.button("Salvar JSON...", this::salvarJson);
	private final JTextArea areaJson = new JTextArea(16, 70);
	private final JLabel status = new JLabel(" ");

	private final List<SwingWorker<?, ?>> workers = new CopyOnWriteArrayList<>();
	private Path arquivoAnexada;
	private Path arquivoOriginal;
	private Path arquivoDestacada;
	private String ultimoJson;

	public ValidacaoPanel(CertificadoContext context) {
		this.context = context;
		setLayout(new BorderLayout(0, 10));

		ButtonGroup grupo = new ButtonGroup();
		grupo.add(rbAnexada);
		grupo.add(rbDestacada);
		rbAnexada.addActionListener(e -> atualizarEstadoCampos());
		rbDestacada.addActionListener(e -> atualizarEstadoCampos());

		txtAnexada.setEditable(false);
		txtOriginal.setEditable(false);
		txtDestacada.setEditable(false);

		add(criarFormulario(), BorderLayout.NORTH);
		areaJson.setEditable(false);
		areaJson.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.PLAIN, 12));
		JScrollPane scroll = new JScrollPane(areaJson);
		scroll.setBorder(BorderFactory.createTitledBorder("JSON de validação"));
		add(scroll, BorderLayout.CENTER);
		btnSalvarJson.setEnabled(false);
		add(criarRodape(), BorderLayout.SOUTH);

		atualizarEstadoCampos();
	}

	private JPanel criarFormulario() {
		JPanel form = new JPanel(new GridBagLayout());
		GridBagConstraints gbc = new GridBagConstraints();
		gbc.insets = new Insets(4, 4, 4, 4);
		gbc.anchor = GridBagConstraints.WEST;

		gbc.gridx = 0;
		gbc.gridy = 0;
		gbc.gridwidth = 3;
		JPanel radios = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
		radios.add(rbAnexada);
		radios.add(rbDestacada);
		form.add(radios, gbc);

		gbc.gridwidth = 1;
		gbc.gridx = 0;
		gbc.gridy = 1;
		gbc.weightx = 0;
		gbc.fill = GridBagConstraints.NONE;
		form.add(new JLabel("Arquivo .p7m:"), gbc);
		gbc.gridx = 1;
		gbc.weightx = 1;
		gbc.fill = GridBagConstraints.HORIZONTAL;
		form.add(txtAnexada, gbc);
		gbc.gridx = 2;
		gbc.weightx = 0;
		gbc.fill = GridBagConstraints.NONE;
		form.add(btnEscolherAnexada, gbc);

		gbc.gridx = 0;
		gbc.gridy = 2;
		form.add(new JLabel("Arquivo original:"), gbc);
		gbc.gridx = 1;
		gbc.weightx = 1;
		gbc.fill = GridBagConstraints.HORIZONTAL;
		form.add(txtOriginal, gbc);
		gbc.gridx = 2;
		gbc.weightx = 0;
		gbc.fill = GridBagConstraints.NONE;
		form.add(btnEscolherOriginal, gbc);

		gbc.gridx = 0;
		gbc.gridy = 3;
		form.add(new JLabel("Arquivo .p7s:"), gbc);
		gbc.gridx = 1;
		gbc.weightx = 1;
		gbc.fill = GridBagConstraints.HORIZONTAL;
		form.add(txtDestacada, gbc);
		gbc.gridx = 2;
		gbc.weightx = 0;
		gbc.fill = GridBagConstraints.NONE;
		form.add(btnEscolherDestacada, gbc);
		return form;
	}

	private JPanel criarRodape() {
		JPanel rodape = new JPanel(new BorderLayout());
		JPanel botoes = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
		botoes.add(btnValidar);
		botoes.add(btnSalvarJson);
		rodape.add(botoes, BorderLayout.NORTH);
		rodape.add(status, BorderLayout.SOUTH);
		return rodape;
	}

	void ativar(UiHost host) {
		this.host = host;
	}

	private void atualizarEstadoCampos() {
		boolean anexada = rbAnexada.isSelected();
		txtAnexada.setEnabled(anexada);
		btnEscolherAnexada.setEnabled(anexada);
		txtOriginal.setEnabled(!anexada);
		btnEscolherOriginal.setEnabled(!anexada);
		txtDestacada.setEnabled(!anexada);
		btnEscolherDestacada.setEnabled(!anexada);
	}

	private void escolherArquivo(int tipo) {
		if (GraphicsEnvironment.isHeadless()) {
			return;
		}
		JFileChooser chooser = new JFileChooser();
		chooser.setDialogTitle(switch (tipo) {
			case 0 -> "Selecionar assinatura anexada (.p7m)";
			case 1 -> "Selecionar arquivo original";
			default -> "Selecionar assinatura destacada (.p7s)";
		});
		if (tipo == 0) {
			chooser.setFileFilter(new FileNameExtensionFilter("Assinatura CMS anexada (*.p7m)", "p7m"));
		} else if (tipo == 2) {
			chooser.setFileFilter(new FileNameExtensionFilter("Assinatura CMS destacada (*.p7s)", "p7s"));
		}
		if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		Path path = chooser.getSelectedFile().toPath().toAbsolutePath().normalize();
		switch (tipo) {
			case 0 -> {
				arquivoAnexada = path;
				txtAnexada.setText(path.toString());
			}
			case 1 -> {
				arquivoOriginal = path;
				txtOriginal.setText(path.toString());
			}
			default -> {
				arquivoDestacada = path;
				txtDestacada.setText(path.toString());
			}
		}
	}

	private void validar() {
		if (rbAnexada.isSelected()) {
			if (arquivoAnexada == null || !Files.isRegularFile(arquivoAnexada)) {
				falhar("Selecione a assinatura anexada (.p7m).");
				return;
			}
			Path arquivo = arquivoAnexada;
			executar("Validando assinatura anexada...",
					() -> {
						byte[] bytes = Files.readAllBytes(arquivo);
						return context.validacaoService().validar(null, bytes, TipoAssinatura.ATTACHED,
								arquivo.getFileName().toString());
					}, this::exibirResultado);
		} else {
			if (arquivoOriginal == null || !Files.isRegularFile(arquivoOriginal)) {
				falhar("Selecione o arquivo original para validar a assinatura destacada.");
				return;
			}
			if (arquivoDestacada == null || !Files.isRegularFile(arquivoDestacada)) {
				falhar("Selecione a assinatura destacada (.p7s).");
				return;
			}
			Path original = arquivoOriginal;
			Path assinatura = arquivoDestacada;
			executar("Validando assinatura destacada...",
					() -> {
						byte[] conteudo = Files.readAllBytes(original);
						byte[] bytesAssinatura = Files.readAllBytes(assinatura);
						return context.validacaoService().validar(conteudo, bytesAssinatura,
								TipoAssinatura.DETACHED, original.getFileName().toString());
					}, this::exibirResultado);
		}
	}

	private void exibirResultado(ResultadoValidacao resultado) {
		ultimoJson = JsonWriter.toJson(resultado);
		areaJson.setText(ultimoJson);
		areaJson.setCaretPosition(0);
		btnSalvarJson.setEnabled(true);
		if (resultado.valido()) {
			setStatus("Assinatura válida.");
			UiSupport.notificar(host, "Assinatura válida.", TaskNotificationType.SUCCESS);
		} else {
			List<String> erros = resultado.erros();
			setStatus("Assinatura inválida" + (erros == null || erros.isEmpty() ? "." : ": " + String.join("; ", erros)));
			UiSupport.notificar(host, "Assinatura inválida.", TaskNotificationType.WARN);
		}
	}

	private void salvarJson() {
		if (ultimoJson == null) {
			return;
		}
		if (GraphicsEnvironment.isHeadless()) {
			return;
		}
		JFileChooser chooser = new JFileChooser();
		chooser.setDialogTitle("Salvar JSON de validação");
		Path referencia = rbAnexada.isSelected() ? arquivoAnexada : arquivoOriginal;
		if (referencia != null) {
			chooser.setSelectedFile(referencia.toAbsolutePath().getParent()
					.resolve(referencia.getFileName().toString() + ".validacao.json").toFile());
		}
		if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		Path destino = chooser.getSelectedFile().toPath().toAbsolutePath().normalize();
		String json = ultimoJson;
		executar("Salvando JSON...",
				() -> {
					if (destino.getParent() != null) {
						Files.createDirectories(destino.getParent());
					}
					Files.writeString(destino, json, StandardOpenOption.CREATE,
							StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
					return destino;
				},
				arquivo -> {
					setStatus("JSON salvo em " + arquivo + ".");
					UiSupport.notificar(host, "JSON de validação salvo.", TaskNotificationType.SUCCESS);
				});
	}

	private <T> void executar(String descricao, Callable<T> tarefa, Consumer<T> aoConcluir) {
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
	}

	void dispose() {
		cancelarTarefas();
		host = null;
	}
}
