package com.dsg.nexusmod.certificado.support;

import java.nio.file.Path;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.osgi.AppSettingsRepository;
import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.PluginInstallService;
import com.dsg.nexusmod.osgi.PluginScope;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.osgi.PluginSettingsRepository;
import com.dsg.nexusmod.osgi.SimplePluginScope;
import com.dsg.nexusmod.osgi.UnitOfWork;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.updates.PluginUpdateService;

/**
 * PluginServices mínimo para testes de unidade/UI.
 */
public class TestPluginServices implements PluginServices, AutoCloseable {

	private final TestUnitOfWork unitOfWork;
	private final InMemorySettingsService settings;
	private final HostEnvironment environment;
	private final SimplePluginScope scope;

	public TestPluginServices(Path appHome) {
		this.unitOfWork = new TestUnitOfWork();
		this.settings = new InMemorySettingsService();
		this.environment = HostEnvironment.forAppHome(appHome);
		this.scope = new SimplePluginScope("certificado-digital");
	}

	@Override
	public PluginSettingsRepository pluginSettings() {
		return null;
	}

	@Override
	public AppSettingsRepository appSettings() {
		return null;
	}

	@Override
	public UnitOfWork unitOfWork() {
		return unitOfWork;
	}

	@Override
	public SettingsService settings() {
		return settings;
	}

	@Override
	public PluginInstallService install() {
		return null;
	}

	@Override
	public HostEnvironment environment() {
		return environment;
	}

	@Override
	public EventBus events() {
		return null;
	}

	@Override
	public PluginUpdateService updates() {
		return null;
	}

	@Override
	public PluginScope scope() {
		return scope;
	}

	public TestUnitOfWork unitOfWorkConcrete() {
		return unitOfWork;
	}

	public InMemorySettingsService settingsConcrete() {
		return settings;
	}

	@Override
	public void close() {
		scope.close();
		unitOfWork.close();
	}
}
