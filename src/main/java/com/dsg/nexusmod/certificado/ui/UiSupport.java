package com.dsg.nexusmod.certificado.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.UIManager;

import com.dsg.nexusmod.certificado.api.CertificadoInfo;
import com.dsg.nexusmod.controller.UiHost;
import com.dsg.nexusmod.ui.TaskNotificationType;

/**
 * Componentes e helpers visuais compartilhados pelas telas.
 */
final class UiSupport {

	private static final DateTimeFormatter DATA_HORA = DateTimeFormatter
			.ofPattern("dd/MM/yyyy HH:mm")
			.withZone(ZoneId.systemDefault());

	private UiSupport() {
	}

	static void configureHeader(JPanel page, String title, String description) {
		JPanel header = new JPanel();
		header.setOpaque(false);
		header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
		JLabel titleLabel = new JLabel(title);
		titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, 20f));
		titleLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
		header.add(titleLabel);
		if (description != null && !description.isBlank()) {
			JLabel desc = html(description, 760);
			Color muted = UIManager.getColor("Label.disabledForeground");
			desc.setForeground(muted != null ? muted : Color.GRAY);
			desc.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
			desc.setAlignmentX(Component.LEFT_ALIGNMENT);
			header.add(desc);
		}
		page.setLayout(new BorderLayout(0, 12));
		page.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
		page.add(header, BorderLayout.NORTH);
	}

	static JLabel html(String text, int width) {
		return new JLabel("<html><div style='width:" + width + "'>" + text + "</div></html>");
	}

	static JLabel sectionTitle(String text) {
		JLabel label = new JLabel(text);
		label.setFont(label.getFont().deriveFont(Font.BOLD, 14f));
		return label;
	}

	static JButton button(String text, Runnable action) {
		JButton button = new JButton(text);
		button.addActionListener(e -> action.run());
		return button;
	}

	static String formatarData(String iso) {
		if (iso == null || iso.isBlank()) {
			return "-";
		}
		try {
			return DATA_HORA.format(Instant.parse(iso));
		} catch (RuntimeException e) {
			return iso;
		}
	}

	static String descricaoPessoa(CertificadoInfo info) {
		if (info == null || info.pessoa() == null) {
			return "-";
		}
		String tipo = info.pessoa().tipo();
		String documento = "PJ".equals(tipo) ? info.pessoa().cnpj() : info.pessoa().cpf();
		if (tipo == null && documento == null) {
			return "-";
		}
		return (tipo == null ? "" : tipo + " - ") + (documento == null ? "" : documento);
	}

	static void notificar(UiHost host, String mensagem, TaskNotificationType tipo) {
		if (host != null && mensagem != null && !mensagem.isBlank()) {
			try {
				host.addNotification(mensagem, tipo);
			} catch (RuntimeException ignored) {
				// host indisponível
			}
		}
	}

	static void mostrarErro(Component parent, String mensagem) {
		if (GraphicsEnvironment.isHeadless()) {
			return;
		}
		JOptionPane.showMessageDialog(parent, mensagem, "Certificado Digital", JOptionPane.ERROR_MESSAGE);
	}

	static String mensagemErro(Throwable erro) {
		if (erro == null) {
			return "Falha inesperada.";
		}
		String message = erro.getMessage();
		return message == null || message.isBlank() ? "Falha inesperada." : message;
	}
}
