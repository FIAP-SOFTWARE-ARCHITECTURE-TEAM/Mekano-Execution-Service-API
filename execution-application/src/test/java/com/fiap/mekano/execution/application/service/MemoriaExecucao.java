package com.fiap.mekano.execution.application.service;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.model.Execucao;
import com.fiap.mekano.execution.domain.model.ExecucaoEvento;
import com.fiap.mekano.execution.domain.model.FilaStatus;
import com.fiap.mekano.execution.domain.model.OutboxEvent;
import com.fiap.mekano.execution.domain.model.Pagina;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.model.StatusOutboxEvent;
import com.fiap.mekano.execution.domain.port.in.query.FiltroExecucao;
import com.fiap.mekano.execution.domain.port.in.query.FiltroFila;
import com.fiap.mekano.execution.domain.port.out.ExecucaoEventoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.ExecucaoRepositoryPort;
import com.fiap.mekano.execution.domain.port.out.MudancaExecucao;
import com.fiap.mekano.execution.domain.port.out.OutboxEventPort;
import com.fiap.mekano.execution.domain.port.out.PersistenciaTransacionalPort;
import com.fiap.mekano.execution.domain.port.out.ProcessedEventPort;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Armazenamento em memória que implementa todas as portas de persistência, com a mesma semântica
 * do DynamoDB: gravação atômica com bloqueio otimista por versão, fila ordenada por partição e
 * {@code FILA_ORDEM}, histórico e outbox.
 */
class MemoriaExecucao implements ExecucaoRepositoryPort, ExecucaoEventoRepositoryPort,
        OutboxEventPort, ProcessedEventPort, PersistenciaTransacionalPort {

    final Map<UUID, Execucao> execucoes = new LinkedHashMap<>();
    final List<ExecucaoEvento> historico = new ArrayList<>();
    final Map<UUID, OutboxEvent> outbox = new LinkedHashMap<>();
    final Set<UUID> processados = new HashSet<>();
    int gravacoes;
    RuntimeException falhaNaProximaGravacao;

    // ------------------------------------------------------------ gravação

    @Override
    public void gravar(MudancaExecucao mudanca) {
        if (falhaNaProximaGravacao != null) {
            RuntimeException falha = falhaNaProximaGravacao;
            falhaNaProximaGravacao = null;
            throw falha;
        }
        Execucao nova = mudanca.execucao();
        if (nova != null) {
            Execucao atual = execucoes.get(nova.getOsUuid());
            if (nova.getVersion() == null && atual != null) {
                throw AppException.conflito("A execução já existe");
            }
            if (nova.getVersion() != null && (atual == null || !nova.getVersion().equals(atual.getVersion()))) {
                throw AppException.concorrencia("Versão desatualizada");
            }
        }
        if (mudanca.processado() != null && processados.contains(mudanca.processado().eventoId())) {
            throw AppException.conflito("Evento já processado");
        }
        for (UUID id : mudanca.reenfileirar()) {
            if (!outbox.containsKey(id)) {
                throw AppException.naoEncontrado("Evento inexistente");
            }
        }
        if (nova != null) {
            nova.atualizarVersaoPersistida(nova.getVersion() == null ? 0 : nova.getVersion() + 1);
            execucoes.put(nova.getOsUuid(), nova);
        }
        historico.addAll(mudanca.eventos());
        mudanca.outbox().forEach(evento -> outbox.put(evento.eventId(), evento));
        mudanca.reenfileirar().forEach(id -> reenfileirar(id, mudanca.agora()));
        if (mudanca.processado() != null) {
            processados.add(mudanca.processado().eventoId());
        }
        gravacoes++;
    }

    // ------------------------------------------------------------ leitura

    @Override
    public Optional<Execucao> buscarPorOsUuid(UUID osUuid) {
        return Optional.ofNullable(execucoes.get(osUuid));
    }

    @Override
    public Pagina<Execucao> listar(FiltroExecucao filtro) {
        List<Execucao> todas = execucoes.values().stream()
                .filter(e -> filtro.status() == null || e.getStatus() == filtro.status())
                .filter(e -> filtro.fase() == null || e.getFase() == filtro.fase())
                .filter(e -> filtro.mecanicoUuid() == null || filtro.mecanicoUuid().equals(e.getMecanicoUuid()))
                .sorted(Comparator.comparing(Execucao::getEntrouEm).reversed())
                .toList();
        int de = Math.min(filtro.page() * filtro.size(), todas.size());
        int ate = Math.min(de + filtro.size(), todas.size());
        return new Pagina<>(todas.subList(de, ate), filtro.page(), filtro.size(), todas.size());
    }

    @Override
    public List<Execucao> listarFila(FiltroFila filtro) {
        List<Execucao> fila = new ArrayList<>();
        for (FilaStatus particao : FilaStatus.ordemDaFila()) {
            execucoes.values().stream()
                    .filter(e -> e.filaStatus().filter(particao::equals).isPresent())
                    .filter(e -> filtro.prioridade() == null || e.getPrioridade().getValor() == filtro.prioridade())
                    .filter(e -> filtro.fase() == null || e.getFase() == filtro.fase())
                    .filter(e -> filtro.status() == null || e.getStatus() == filtro.status())
                    .filter(e -> filtro.mecanicoUuid() == null || filtro.mecanicoUuid().equals(e.getMecanicoUuid()))
                    .sorted(Comparator.comparing(e -> e.filaOrdem().orElseThrow()))
                    .forEach(fila::add);
        }
        return fila;
    }

    @Override
    public List<Execucao> listarPorStatuses(List<StatusExecucao> statuses, int limite) {
        return execucoes.values().stream()
                .filter(e -> statuses.contains(e.getStatus()))
                .sorted(Comparator.comparing(Execucao::getEntrouEm))
                .limit(limite)
                .toList();
    }

    @Override
    public Pagina<ExecucaoEvento> listarPorOsUuid(UUID osUuid, int page, int size) {
        List<ExecucaoEvento> todos = historico.stream()
                .filter(e -> e.getOsUuid().equals(osUuid))
                .sorted(Comparator.comparing(ExecucaoEvento::getOcorridoEm).reversed())
                .toList();
        int de = Math.min(page * size, todos.size());
        int ate = Math.min(de + size, todos.size());
        return new Pagina<>(todos.subList(de, ate), page, size, todos.size());
    }

    @Override
    public boolean jaProcessado(UUID eventoId) {
        return processados.contains(eventoId);
    }

    // ------------------------------------------------------------ outbox

    @Override
    public List<OutboxEvent> buscarPendentes(int limite) {
        return outbox.values().stream()
                .filter(e -> e.status() == StatusOutboxEvent.PENDING)
                .sorted(Comparator.comparing(OutboxEvent::createdAt))
                .limit(limite)
                .toList();
    }

    @Override
    public Optional<OutboxEvent> buscarPorEventId(UUID eventId) {
        return Optional.ofNullable(outbox.get(eventId));
    }

    @Override
    public void marcarPublicado(UUID eventId, LocalDateTime publicadoEm) {
        OutboxEvent e = outbox.get(eventId);
        outbox.put(eventId, new OutboxEvent(e.eventId(), e.aggregateId(), e.eventType(), e.payload(),
                StatusOutboxEvent.PUBLISHED, e.attempts(), e.lastError(), e.createdAt(), publicadoEm));
    }

    @Override
    public boolean registrarFalha(UUID eventId, String erro, int maxTentativas, LocalDateTime agora) {
        OutboxEvent e = outbox.get(eventId);
        int tentativas = e.attempts() + 1;
        boolean definitiva = tentativas >= maxTentativas;
        outbox.put(eventId, new OutboxEvent(e.eventId(), e.aggregateId(), e.eventType(), e.payload(),
                definitiva ? StatusOutboxEvent.FAILED : e.status(), tentativas, erro, e.createdAt(), null));
        return definitiva;
    }

    @Override
    public void reenfileirar(UUID eventId, LocalDateTime agora) {
        OutboxEvent e = outbox.get(eventId);
        if (e == null) {
            throw AppException.naoEncontrado("Evento inexistente");
        }
        outbox.put(eventId, new OutboxEvent(e.eventId(), e.aggregateId(), e.eventType(), e.payload(),
                StatusOutboxEvent.PENDING, 0, null, e.createdAt(), null));
    }
}
