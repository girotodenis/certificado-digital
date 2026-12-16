package com.dsg.nexusmod.certificado.extension;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.certificado.settings.CertificadoSettings;
import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsField;

/**
 * Seção "Certificado Digital" em Configurações globais.
 */
@Extension
public class CertificadoSettingsContributor implements SettingsContributor {

	@Override
	public String id() {
		return CertificadoSettings.NAMESPACE;
	}

	@Override
	public String title() {
		return "Certificado Digital";
	}

	@Override
	public String iconDescription() {
		return "FileChooser.detailsViewIcon";
	}

	@Override
	public List<SettingsField> fields() {
		return CertificadoSettings.fields();
	}
}
