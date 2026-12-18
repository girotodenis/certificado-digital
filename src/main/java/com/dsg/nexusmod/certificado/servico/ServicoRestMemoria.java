package com.dsg.nexusmod.certificado.servico;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.lang.management.RuntimeMXBean;
import java.lang.management.ThreadMXBean;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Coleta métricas de memória/CPU/threads. O plugin compartilha a JVM do
 * NexusMod; os valores representam a JVM inteira, não isoladamente o serviço.
 */
public final class ServicoRestMemoria {

	private ServicoRestMemoria() {
	}

	public record MemoriaInfo(long heapUsadoBytes, long heapMaxBytes, long nonHeapUsadoBytes, long rssBytes,
			int threadsAtivas, int threadsPico, double cpuProcesso, double loadSistema, long jvmUptimeMs,
			String amostradoEm) {
	}

	public static MemoriaInfo coletar() {
		MemoryMXBean memoria = ManagementFactory.getMemoryMXBean();
		MemoryUsage heap = memoria.getHeapMemoryUsage();
		MemoryUsage nonHeap = memoria.getNonHeapMemoryUsage();
		ThreadMXBean threads = ManagementFactory.getThreadMXBean();
		RuntimeMXBean runtime = ManagementFactory.getRuntimeMXBean();

		double cpuProcesso = 0;
		double loadSistema = 0;
		java.lang.management.OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
		if (os instanceof com.sun.management.OperatingSystemMXBean sun) {
			cpuProcesso = normalizarCpu(sun.getProcessCpuLoad());
		}
		double load = os.getSystemLoadAverage();
		if (Double.isFinite(load) && load > 0) {
			loadSistema = load;
		}

		return new MemoriaInfo(
				Math.max(0, heap.getUsed()),
				Math.max(0, heap.getMax()),
				Math.max(0, nonHeap.getUsed()),
				rssBytes(),
				Math.max(0, threads.getThreadCount()),
				Math.max(0, threads.getPeakThreadCount()),
				cpuProcesso,
				loadSistema,
				Math.max(0, runtime.getUptime()),
				Instant.now().truncatedTo(ChronoUnit.SECONDS).toString());
	}

	private static double normalizarCpu(double valor) {
		if (!Double.isFinite(valor) || valor < 0) {
			return 0;
		}
		return Math.min(1, valor);
	}

	private static long rssBytes() {
		Path status = Path.of("/proc/self/status");
		if (!Files.isRegularFile(status)) {
			return 0;
		}
		try {
			List<String> linhas = Files.readAllLines(status, StandardCharsets.UTF_8);
			for (String linha : linhas) {
				if (linha.startsWith("VmRSS:")) {
					String valor = linha.substring("VmRSS:".length()).trim();
					String[] partes = valor.split("\\s+");
					if (partes.length > 0) {
						return Long.parseLong(partes[0]) * 1024L;
					}
				}
			}
		} catch (IOException | NumberFormatException e) {
			// RSS indisponível neste sistema
		}
		return 0;
	}
}
