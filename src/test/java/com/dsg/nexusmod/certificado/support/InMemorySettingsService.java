package com.dsg.nexusmod.certificado.support;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;

/**
 * SettingsService em memória para testes.
 */
public class InMemorySettingsService implements SettingsService {

	private final Map<String, Map<String, String>> values = new ConcurrentHashMap<>();
	private final List<SettingsContributor> contributors = new CopyOnWriteArrayList<>();

	@Override
	public String get(String pluginId, String key, String defaultValue) {
		return values.getOrDefault(pluginId, Map.of()).getOrDefault(key, defaultValue);
	}

	@Override
	public void set(String pluginId, String key, String value) {
		values.computeIfAbsent(pluginId, id -> new ConcurrentHashMap<>()).put(key, value);
	}

	@Override
	public Map<String, String> getAll(String pluginId) {
		return new LinkedHashMap<>(values.getOrDefault(pluginId, Map.of()));
	}

	@Override
	public void register(SettingsContributor contributor) {
		contributors.add(contributor);
	}

	@Override
	public void unregister(SettingsContributor contributor) {
		contributors.removeIf(item -> item == contributor
				|| (item.id() != null && item.id().equals(contributor.id())));
	}

	@Override
	public List<SettingsContributor> getContributors() {
		return new ArrayList<>(contributors);
	}
}
