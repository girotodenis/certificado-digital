package com.dsg.nexusmod.certificado.servico;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Contadores e últimos eventos do serviço REST, sem armazenar conteúdos ou
 * segredos.
 */
public final class ServicoRestStatistics {

	private static final int MAX_EVENTOS = 50;

	public record Snapshot(long requisicoes, long requisicoesAtivas, long assinaturasOk, long assinaturasErro,
			long validacoesOk, long validacoesErro, long bytesAssinados, String ultimaRequisicaoEm) {
	}

	public record Evento(String horario, String metodo, String rota, int status, long duracaoMs) {
	}

	private final AtomicLong requisicoes = new AtomicLong();
	private final AtomicLong requisicoesAtivas = new AtomicLong();
	private final AtomicLong assinaturasOk = new AtomicLong();
	private final AtomicLong assinaturasErro = new AtomicLong();
	private final AtomicLong validacoesOk = new AtomicLong();
	private final AtomicLong validacoesErro = new AtomicLong();
	private final AtomicLong bytesAssinados = new AtomicLong();
	private final AtomicLong ultimaRequisicaoEpochMs = new AtomicLong();
	private final ConcurrentLinkedDeque<Evento> eventos = new ConcurrentLinkedDeque<>();

	public void requisicaoIniciada() {
		requisicoes.incrementAndGet();
		requisicoesAtivas.incrementAndGet();
		ultimaRequisicaoEpochMs.set(System.currentTimeMillis());
	}

	public void requisicaoFinalizada(String metodo, String rota, int status, long duracaoMs) {
		requisicoesAtivas.updateAndGet(valor -> Math.max(0, valor - 1));
		eventos.addFirst(new Evento(Instant.now().truncatedTo(ChronoUnit.SECONDS).toString(), metodo, rota, status,
				Math.max(0, duracaoMs)));
		while (eventos.size() > MAX_EVENTOS) {
			eventos.pollLast();
		}
	}

	public void assinaturaOk(long bytes) {
		assinaturasOk.incrementAndGet();
		bytesAssinados.addAndGet(Math.max(0, bytes));
	}

	public void assinaturaErro() {
		assinaturasErro.incrementAndGet();
	}

	public void validacaoOk() {
		validacoesOk.incrementAndGet();
	}

	public void validacaoErro() {
		validacoesErro.incrementAndGet();
	}

	public Snapshot snapshot() {
		long ultima = ultimaRequisicaoEpochMs.get();
		String ultimaTexto = ultima <= 0 ? null
				: Instant.ofEpochMilli(ultima).truncatedTo(ChronoUnit.SECONDS).toString();
		return new Snapshot(requisicoes.get(), Math.max(0, requisicoesAtivas.get()), assinaturasOk.get(),
				assinaturasErro.get(), validacoesOk.get(), validacoesErro.get(), bytesAssinados.get(), ultimaTexto);
	}

	public List<Evento> eventos() {
		return new ArrayList<>(eventos);
	}
}
