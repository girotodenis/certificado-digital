package com.dsg.nexusmod.certificado.ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;

import com.dsg.nexusmod.certificado.CertificadoContext;
import com.dsg.nexusmod.certificado.api.OpcoesAssinatura;
import com.dsg.nexusmod.certificado.api.ResultadoAssinatura;
import com.dsg.nexusmod.certificado.api.TipoAssinatura;
import com.dsg.nexusmod.certificado.assinatura.AssinaturaGeradaBytes;
import com.dsg.nexusmod.certificado.assinatura.ResultadoOperacaoAssinatura;
import com.dsg.nexusmod.certificado.certificado.SelecaoCertificado;
import com.dsg.nexusmod.certificado.certificado.SelecaoModel;
import com.dsg.nexusmod.certificado.json.JsonWriter;
import com.dsg.nexusmod.certificado.ui.dialogs.PinDialog;
import com.dsg.nexusmod.controller.UiHost;
import com.dsg.nexusmod.ui.TaskNotificationType;

/**
 * Aba Assinar arquivo: escolha do arquivo, opções de formato e exibição do
 * JSON de retorno.
 */
public class AssinaturaPanel extends JPanel {

	private static final long serialVersionUID = 1L;

	private final transient CertificadoContext context;
	private final transient SelecaoModel selecaoModel;
	private transient UiHost host;

	private final JLabel lblSelecao = new JLabel("-");
	private final JTextField txtArquivo = new JTextField(36);
	private final JTextField txtDestino = new JTextField(36);
	private final JTextField txtAlgoritmo = new JTextField(18);
	private final JCheckBox chkAnexada = new JCheckBox("Anexada (.p7m)");
	private final JCheckBox chkDestacada = new JCheckBox("Destacada (.p7s)");
	private final JCheckBox chkIncluirCadeia = new JCheckBox("Incluir cadeia no CMS");
	private final JCheckBox chkBloquearVencido = new JCheckBox("Bloquear certificado vencido");
	private final JButton btnAssinar = UiSupport.button("Assinar arquivo", this::assinar);
	private final JButton btnSalvarJson = UiSupport.button("Salvar JSON...", this::salvarJson);
	private final JTextArea areaJson = new JTextArea(16, 70);
	private final JLabel status = new JLabel(" ");

	private final List<SwingWorker<?, ?>> workers = new CopyOnWriteArrayList<>();
	private final Consumer<SelecaoCertificado> selecaoListener = selecao -> SwingUtilities.invokeLater(this::atualizarSelecao);
	private Path arquivoSelecionado;
	private Path destinoSelecionado;
	private String ultimoJson;
	private char[] credencialPendente;

	public AssinaturaPanel(CertificadoContext context, SelecaoModel selecaoModel) {
		this.context = context;
		this.selecaoModel = selecaoModel;
		setLayout(new BorderLayout(0, 10));

		txtArquivo.setEditable(false);
		txtDestino.setEditable(false);
		chkAnexada.setSelected(context.settings().gerarAnexada());
		chkDestacada.setSelected(context.settings().gerarDestacada());
		chkIncluirCadeia.setSelected(context.settings().incluirCadeia());
		chkBloquearVencido.setSelected(context.settings().bloquearCertificadoVencido());
		txtAlgoritmo.setText(context.settings().algoritmo());

		add(criarFormulario(), BorderLayout.NORTH);
		areaJson.setEditable(false);
		areaJson.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.PLAIN, 12));
		JScrollPane scroll = new JScrollPane(areaJson);
		scroll.setBorder(BorderFactory.createTitledBorder("JSON de retorno"));
		add(scroll, BorderLayout.CENTER);
		btnSalvarJson.setEnabled(false);
		add(criarRodape(), BorderLayout.SOUTH);

		selecaoModel.addListener(selecaoListener);
		atualizarSelecao();
	}

	private JPanel criarFormulario() {
		JPanel form = new JPanel(new GridBagLayout());
		GridBagConstraints gbc = new GridBagConstraints();
		gbc.insets = new Insets(4, 4, 4, 4);
		gbc.anchor = GridBagConstraints.WEST;

		gbc.gridx = 0;
		gbc.gridy = 0;
		form.add(new JLabel("Certificado:"), gbc);
		gbc.gridx = 1;
		gbc.gridwidth = 2;
		gbc.weightx = 1;
		gbc.fill = GridBagConstraints.HORIZONTAL;
		form.add(lblSelecao, gbc);

		gbc.gridx = 0;
		gbc.gridy = 1;
		gbc.weightx = 0;
		gbc.fill = GridBagConstraints.NONE;
		form.add(new JLabel("Arquivo:"), gbc);
		gbc.gridx = 1;
		gbc.gridwidth = 1;
		gbc.weightx = 1;
		gbc.fill = GridBagConstraints.HORIZONTAL;
		form.add(txtArquivo, gbc);
		gbc.gridx = 2;
		gbc.weightx = 0;
		gbc.fill = GridBagConstraints.NONE;
		form.add(UiSupport.button("Escolher arquivo...", this::escolherArquivo), gbc);

		gbc.gridx = 0;
		gbc.gridy = 2;
		form.add(new JLabel("Destino:"), gbc);
		gbc.gridx = 1;
		gbc.weightx = 1;
		gbc.fill = GridBagConstraints.HORIZONTAL;
		form.add(txtDestino, gbc);
		gbc.gridx = 2;
		gbc.weightx = 0;
		gbc.fill = GridBagConstraints.NONE;
		form.add(UiSupport.button("Escolher pasta...", this::escolherDestino), gbc);

		gbc.gridx = 1;
		gbc.gridy = 3;
		gbc.gridwidth = 2;
		gbc.fill = GridBagConstraints.HORIZONTAL;
		JPanel formatos = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
		formatos.add(chkAnexada);
		formatos.add(chkDestacada);
		form.add(formatos, gbc);

		gbc.gridy = 4;
		JPanel opcoes = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
		opcoes.add(chkIncluirCadeia);
		opcoes.add(chkBloquearVencido);
		opcoes.add(new JLabel("Algoritmo:"));
		opcoes.add(txtAlgoritmo);
		form.add(opcoes, gbc);

		gbc.gridy = 5;
		JLabel dica = new JLabel("Se a pasta de destino ficar vazia, as assinaturas são gravadas junto ao arquivo.");
		form.add(dica, gbc);
		return form;
	}

	private JPanel criarRodape() {
		JPanel rodape = new JPanel(new BorderLayout());
		JPanel botoes = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
		botoes.add(btnAssinar);
		botoes.add(btnSalvarJson);
		rodape.add(botoes, BorderLayout.NORTH);
		rodape.add(status, BorderLayout.SOUTH);
		return rodape;
	}

	void ativar(UiHost host) {
		this.host = host;
		atualizarSelecao();
	}

	void onShow() {
		atualizarSelecao();
	}

	private void atualizarSelecao() {
		SelecaoCertificado selecao = selecaoModel.get();
		if (selecao == null) {
			selecao = context.sessaoCertificado().selecaoAtual().orElse(null);
			if (selecao != null) {
				selecaoModel.set(selecao);
				return;
			}
		}
		if (selecao == null) {
			lblSelecao.setText("Nenhum certificado selecionado. Escolha um na aba Dispositivos/Certificados.");
		} else {
			String titular = selecao.snapshot() == null ? "" : " - " + selecao.snapshot().titular();
			lblSelecao.setText(selecao.rotulo() + titular);
		}
	}

	private void escolherArquivo() {
		if (GraphicsEnvironment.isHeadless()) {
			return;
		}
		JFileChooser chooser = new JFileChooser();
		chooser.setDialogTitle("Selecionar arquivo para assinatura");
		if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		arquivoSelecionado = chooser.getSelectedFile().toPath().toAbsolutePath().normalize();
		txtArquivo.setText(arquivoSelecionado.toString());
		setStatus("Arquivo selecionado.");
	}

	private void escolherDestino() {
		if (GraphicsEnvironment.isHeadless()) {
			return;
		}
		JFileChooser chooser = new JFileChooser();
		chooser.setDialogTitle("Selecionar pasta de destino");
		chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
		if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		destinoSelecionado = chooser.getSelectedFile().toPath().toAbsolutePath().normalize();
		txtDestino.setText(destinoSelecionado.toString());
	}

	private void assinar() {
		if (arquivoSelecionado == null || !Files.isRegularFile(arquivoSelecionado)) {
			falhar("Selecione o arquivo que será assinado.");
			return;
		}
		SelecaoCertificado selecao = selecaoModel.get();
		if (selecao == null) {
			selecao = context.sessaoCertificado().selecaoAtual().orElse(null);
			if (selecao != null) {
				selecaoModel.set(selecao);
			}
		}
		if (selecao == null) {
			falhar("Selecione um certificado na aba Dispositivos/Certificados.");
			return;
		}
		if (!chkAnexada.isSelected() && !chkDestacada.isSelected()) {
			falhar("Selecione ao menos um formato de assinatura (anexada ou destacada).");
			return;
		}
		final SelecaoCertificado selecaoEscolhida = selecao;

		char[] credencial = context.sessaoCertificado().credencialPara(selecaoEscolhida);
		if (credencial == null && selecaoEscolhida.origem() != SelecaoCertificado.Origem.WINDOWS_MY) {
			if (GraphicsEnvironment.isHeadless()) {
				credencial = null;
			} else if (selecaoEscolhida.origem() == SelecaoCertificado.Origem.A1) {
				credencial = PinDialog.solicitarCredencial(this, "Senha do certificado A1",
						"Informe a senha do certificado A1 para assinar o arquivo:");
			} else if (selecaoEscolhida.origem() == SelecaoCertificado.Origem.PKCS11) {
				credencial = PinDialog.solicitarCredencial(this, "PIN do token A3",
						"Informe o PIN do token A3 para assinar o arquivo:");
			}
			if (credencial == null) {
				setStatus("Operação cancelada.");
				return;
			}
		}

		String algoritmo = txtAlgoritmo.getText() == null ? "" : txtAlgoritmo.getText().trim();
		OpcoesAssinatura opcoes = OpcoesAssinatura.builder(selecaoEscolhida.idApi())
				.alias(selecaoEscolhida.alias())
				.gerarAnexada(chkAnexada.isSelected())
				.gerarDestacada(chkDestacada.isSelected())
				.algoritmo(algoritmo.isBlank() ? null : algoritmo)
				.incluirCadeia(chkIncluirCadeia.isSelected())
				.bloquearCertificadoVencido(chkBloquearVencido.isSelected())
				.build();
		final char[] credencialFinal = credencial;
		final Path arquivo = arquivoSelecionado;
		final Path destinoDir = destinoSelecionado != null
				? destinoSelecionado
				: arquivo.toAbsolutePath().getParent();
		credencialPendente = credencialFinal;

		executar("Assinando arquivo...", () -> assinarTarefa(selecaoEscolhida, credencialFinal, arquivo, destinoDir, opcoes),
				resultado -> {
					credencialPendente = null;
					ultimoJson = JsonWriter.toJson(resultado);
					areaJson.setText(ultimoJson);
					areaJson.setCaretPosition(0);
					btnSalvarJson.setEnabled(true);
					if (resultado.ok()) {
						int total = resultado.assinaturas() == null ? 0 : resultado.assinaturas().size();
						setStatus("Assinatura(s) gerada(s): " + total + ".");
						UiSupport.notificar(host, "Arquivo assinado com sucesso.", TaskNotificationType.SUCCESS);
					} else {
						setStatus("Falha ao assinar: " + resultado.erros());
						UiSupport.notificar(host, "Falha ao assinar o arquivo.", TaskNotificationType.ERROR);
					}
				});
	}

	private ResultadoAssinatura assinarTarefa(SelecaoCertificado selecao, char[] credencial, Path arquivo,
			Path destinoDir, OpcoesAssinatura opcoes) throws Exception {
		try {
			byte[] conteudo = Files.readAllBytes(arquivo);
			Instant modificadoEm = Files.getLastModifiedTime(arquivo).toInstant();
			ResultadoOperacaoAssinatura operacao = context.certificadoManager().assinar(
					selecao, credencial, conteudo, arquivo.getFileName().toString(), modificadoEm, opcoes);
			Path pasta = destinoDir == null ? arquivo.getParent() : destinoDir;
			if (pasta != null) {
				Files.createDirectories(pasta);
			}
			String caminhoAnexada = null;
			String caminhoDestacada = null;
			for (AssinaturaGeradaBytes gerada : operacao.assinaturas()) {
				String sufixo = gerada.tipo() == TipoAssinatura.ATTACHED ? ".p7m" : ".p7s";
				Path destino = pasta == null
						? Path.of(arquivo.getFileName().toString() + sufixo)
						: pasta.resolve(arquivo.getFileName().toString() + sufixo);
				escreverArquivo(destino, gerada.bytes());
				if (gerada.tipo() == TipoAssinatura.ATTACHED) {
					caminhoAnexada = destino.toAbsolutePath().toString();
				} else {
					caminhoDestacada = destino.toAbsolutePath().toString();
				}
			}
			return operacao.resultadoComCaminhos(caminhoAnexada, caminhoDestacada);
		} finally {
			if (credencial != null) {
				Arrays.fill(credencial, '\0');
			}
		}
	}

	private static void escreverArquivo(Path destino, byte[] bytes) throws IOException {
		Files.write(destino, bytes, StandardOpenOption.CREATE,
				StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
	}

	private void salvarJson() {
		if (ultimoJson == null) {
			return;
		}
		if (GraphicsEnvironment.isHeadless()) {
			return;
		}
		JFileChooser chooser = new JFileChooser();
		chooser.setDialogTitle("Salvar JSON de retorno");
		if (arquivoSelecionado != null) {
			String nome = arquivoSelecionado.getFileName().toString() + ".json";
			chooser.setSelectedFile((destinoSelecionado == null
					? arquivoSelecionado.toAbsolutePath().getParent()
					: destinoSelecionado).resolve(nome).toFile());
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
					UiSupport.notificar(host, "JSON de retorno salvo.", TaskNotificationType.SUCCESS);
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
		if (credencialPendente != null) {
			Arrays.fill(credencialPendente, '\0');
			credencialPendente = null;
		}
	}

	void dispose() {
		cancelarTarefas();
		selecaoModel.removeListener(selecaoListener);
		host = null;
	}

	void limparResultado() {
		ultimoJson = null;
		areaJson.setText("");
		btnSalvarJson.setEnabled(false);
	}
}
