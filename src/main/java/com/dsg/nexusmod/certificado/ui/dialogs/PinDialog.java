package com.dsg.nexusmod.certificado.ui.dialogs;

import java.awt.Component;
import java.util.List;

import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPasswordField;

import com.dsg.nexusmod.certificado.api.CertificadoInfo;
import com.dsg.nexusmod.certificado.certificado.CertificadoListado;

/**
 * Diálogos modais para captura de senha/PIN e escolha de certificado. Segredos
 * são mantidos apenas em {@code char[]} temporário e nunca logados.
 */
public final class PinDialog {

	private PinDialog() {
	}

	public static char[] solicitarCredencial(Component parent, String titulo, String mensagem) {
		JPasswordField field = new JPasswordField(24);
		Object[] conteudo = { new JLabel(mensagem), field };
		Object[] opcoes = { "Confirmar", "Cancelar" };
		int resultado = JOptionPane.showOptionDialog(parent, conteudo, titulo,
				JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE, null, opcoes, opcoes[0]);
		if (resultado != 0) {
			return null;
		}
		return field.getPassword();
	}

	public static String selecionarCertificado(Component parent, String titulo, List<CertificadoListado> certificados) {
		if (certificados == null || certificados.isEmpty()) {
			return null;
		}
		if (certificados.size() == 1) {
			return certificados.get(0).alias();
		}
		Object[] opcoes = new Object[certificados.size()];
		for (int i = 0; i < certificados.size(); i++) {
			opcoes[i] = descrever(certificados.get(i));
		}
		Object escolhido = JOptionPane.showInputDialog(parent,
				"Selecione o certificado que será utilizado:", titulo,
				JOptionPane.QUESTION_MESSAGE, null, opcoes, opcoes[0]);
		if (escolhido == null) {
			return null;
		}
		for (int i = 0; i < opcoes.length; i++) {
			if (opcoes[i].equals(escolhido)) {
				return certificados.get(i).alias();
			}
		}
		return null;
	}

	private static String descrever(CertificadoListado certificado) {
		CertificadoInfo info = certificado.info();
		if (info == null) {
			return certificado.alias();
		}
		String validade = info.validoAte() == null ? "" : " (válido até " + info.validoAte() + ")";
		return info.titular() + " - serial " + info.serial() + validade;
	}
}
