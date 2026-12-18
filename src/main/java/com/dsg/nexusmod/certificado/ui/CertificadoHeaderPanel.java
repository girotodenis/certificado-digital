package com.dsg.nexusmod.certificado.ui;

import java.awt.Component;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.event.HierarchyEvent;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;

import com.dsg.nexusmod.certificado.api.CertificadoInfo;
import com.dsg.nexusmod.certificado.api.PessoaDto;
import com.dsg.nexusmod.certificado.certificado.CertificadoManager;
import com.dsg.nexusmod.certificado.certificado.SelecaoCertificado;
import com.dsg.nexusmod.certificado.certificado.SessaoCertificado;
import com.dsg.nexusmod.certificado.ui.dialogs.PinDialog;

/**
 * Painel do cabeçalho com os dados do certificado padrão desbloqueado e
 * solicitação única da senha/PIN ao entrar na aplicação.
 */
public class CertificadoHeaderPanel extends JPanel {

	private static final long serialVersionUID = 1L;

	private final transient SessaoCertificado sessao;
	private final JLabel lblNome = new JLabel();
	private final JLabel lblDocumento = new JLabel();
	private final Consumer<SelecaoCertificado> sessaoListener = selecao -> SwingUtilities.invokeLater(this::atualizar);
	private final AtomicBoolean desbloqueioIniciado = new AtomicBoolean(false);
	private transient SwingWorker<Void, Void> worker;
	private boolean disposed;

	public CertificadoHeaderPanel(SessaoCertificado sessao) {
		this.sessao = sessao;
		setOpaque(false);
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		lblNome.setFont(lblNome.getFont().deriveFont(Font.BOLD));
		lblNome.setAlignmentX(Component.LEFT_ALIGNMENT);
		lblDocumento.setAlignmentX(Component.LEFT_ALIGNMENT);
		add(lblNome);
		add(lblDocumento);
		sessao.adicionarListener(sessaoListener);
		atualizar();
		addHierarchyListener(event -> {
			if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) {
				agendarDesbloqueioInicial();
			}
		});
		if (isShowing()) {
			agendarDesbloqueioInicial();
		}
	}

	private void agendarDesbloqueioInicial() {
		if (GraphicsEnvironment.isHeadless() || disposed) {
			return;
		}
		SwingUtilities.invokeLater(this::iniciarDesbloqueioInicial);
	}

	private void iniciarDesbloqueioInicial() {
		if (disposed || !desbloqueioIniciado.compareAndSet(false, true)) {
			return;
		}
		if (!sessao.temPadraoConfigurado() || sessao.estaDesbloqueado() || !sessao.padraoDisponivel()) {
			atualizar();
			return;
		}
		String id = sessao.idPadrao();
		if ("windows-my".equalsIgnoreCase(id)) {
			desbloquearAsync(null);
			return;
		}
		solicitarCredencialInicial();
	}

	private void solicitarCredencialInicial() {
		if (disposed || GraphicsEnvironment.isHeadless()) {
			return;
		}
		String id = sessao.idPadrao();
		if (id == null || id.isBlank() || "windows-my".equalsIgnoreCase(id)) {
			return;
		}
		boolean a1 = id.startsWith("a1:");
		String titulo = a1 ? "Senha do certificado padrão" : "PIN do token padrão";
		String mensagem = a1
				? "Informe a senha do certificado A1 padrão:"
				: "Informe o PIN do token A3 padrão:";
		char[] credencial = PinDialog.solicitarCredencial(this, titulo, mensagem);
		if (credencial == null) {
			atualizar();
			return;
		}
		desbloquearAsync(credencial);
	}

	private void desbloquearAsync(char[] credencial) {
		SwingWorker<Void, Void> novoWorker = new SwingWorker<>() {
			@Override
			protected Void doInBackground() {
				try {
					sessao.desbloquearPadrao(credencial);
				} finally {
					CertificadoManager.limpar(credencial);
				}
				return null;
			}

			@Override
			protected void done() {
				worker = null;
				if (disposed) {
					return;
				}
				try {
					get();
					atualizar();
				} catch (CancellationException e) {
					atualizar();
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				} catch (ExecutionException e) {
					UiSupport.mostrarErro(CertificadoHeaderPanel.this, UiSupport.mensagemErro(e.getCause()));
					if (!disposed && isShowing()) {
						solicitarCredencialInicial();
					}
				} catch (RuntimeException e) {
					UiSupport.mostrarErro(CertificadoHeaderPanel.this, UiSupport.mensagemErro(e));
				}
			}
		};
		worker = novoWorker;
		novoWorker.execute();
	}

	void atualizar() {
		if (disposed) {
			return;
		}
		SelecaoCertificado selecao = sessao.selecaoAtual().orElse(null);
		if (selecao != null && selecao.snapshot() != null) {
			CertificadoInfo info = selecao.snapshot();
			lblNome.setText(valorOuVazio(info.titular()));
			lblDocumento.setText(descricaoDocumento(info));
			setVisible(true);
		} else if (sessao.temPadraoConfigurado()) {
			lblNome.setText("Certificado Digital");
			lblDocumento.setText(sessao.padraoDisponivel() ? "Aguardando desbloqueio" : "Certificado padrão indisponível");
			setVisible(true);
		} else {
			lblNome.setText("");
			lblDocumento.setText("");
			setVisible(false);
		}
		revalidate();
		repaint();
	}

	private static String valorOuVazio(String valor) {
		return valor == null || valor.isBlank() ? "" : valor;
	}

	static String descricaoDocumento(CertificadoInfo info) {
		if (info == null || info.pessoa() == null) {
			return "";
		}
		PessoaDto pessoa = info.pessoa();
		if (pessoa.cnpj() != null && !pessoa.cnpj().isBlank()) {
			return "CNPJ: " + formatarDocumento(pessoa.cnpj());
		}
		if (pessoa.cpf() != null && !pessoa.cpf().isBlank()) {
			return "CPF: " + formatarDocumento(pessoa.cpf());
		}
		return "";
	}

	private static String formatarDocumento(String documento) {
		String digitos = documento.replaceAll("\\D", "");
		if (digitos.length() == 11) {
			return digitos.substring(0, 3) + "." + digitos.substring(3, 6) + "."
					+ digitos.substring(6, 9) + "-" + digitos.substring(9);
		}
		if (digitos.length() == 14) {
			return digitos.substring(0, 2) + "." + digitos.substring(2, 5) + "."
					+ digitos.substring(5, 8) + "/" + digitos.substring(8, 12) + "-"
					+ digitos.substring(12);
		}
		return documento;
	}

	String nomeExibido() {
		return lblNome.getText();
	}

	String documentoExibido() {
		return lblDocumento.getText();
	}

	public void dispose() {
		disposed = true;
		sessao.removerListener(sessaoListener);
		if (worker != null) {
			worker.cancel(true);
			worker = null;
		}
	}
}
