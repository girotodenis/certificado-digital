package com.dsg.nexusmod.certificado;

import org.pf4j.Plugin;
import org.pf4j.PluginWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Activator PF4J do plugin. Não mantém estado estático; o grafo de serviços é
 * criado no carregamento das extensões e descartado no unload.
 */
public class CertificadoActivator extends Plugin {

	private static final Logger log = LoggerFactory.getLogger(CertificadoActivator.class);

	public CertificadoActivator(PluginWrapper wrapper) {
		super(wrapper);
	}

	@Override
	public void start() {
		log.debug("Plugin Certificado Digital iniciado");
	}

	@Override
	public void stop() {
		log.debug("Plugin Certificado Digital parado");
	}

	@Override
	public void delete() {
		log.debug("Plugin Certificado Digital removido");
	}
}
