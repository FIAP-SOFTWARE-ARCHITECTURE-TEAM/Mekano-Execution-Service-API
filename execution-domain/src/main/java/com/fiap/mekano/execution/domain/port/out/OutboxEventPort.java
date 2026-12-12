package com.fiap.mekano.execution.domain.port.out;

import com.fiap.mekano.execution.domain.model.OutboxEvent;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Porta de persistência do outbox de eventos de saída.
 */
public interface OutboxEventPort {

    /**
     * Persiste um evento do outbox.
     *
     * @param evento evento a salvar
     * @return evento persistido
     */
    OutboxEvent salvar(OutboxEvent evento);

    /**
     * Lista os eventos pendentes, do mais antigo para o mais novo.
     *
     * @param limite quantidade máxima de eventos
     * @return eventos pendentes
     */
    List<OutboxEvent> buscarPendentes(int limite);

    /**
     * Busca um evento pelo {@code eventId}.
     *
     * @param eventId identidade do evento
     * @return evento, se existir
     */
    Optional<OutboxEvent> buscarPorEventId(UUID eventId);

    /**
     * Busca o evento mais recente de um agregado para um tipo.
     *
     * @param aggregateId agregado (o {@code osUuid})
     * @param eventType   tipo do evento
     * @return evento mais recente, se existir
     */
    Optional<OutboxEvent> buscarUltimoPorAggregateETipo(UUID aggregateId, String eventType);

    /**
     * Marca o evento como publicado.
     *
     * @param eventId     identidade do evento
     * @param publicadoEm instante da publicação
     */
    void marcarPublicado(UUID eventId, LocalDateTime publicadoEm);

    /**
     * Registra uma falha de publicação, incrementando as tentativas.
     *
     * @param eventId       identidade do evento
     * @param erro          descrição do erro
     * @param maxTentativas quantidade máxima de tentativas antes de {@code FAILED}
     * @param agora         instante da falha
     */
    void registrarFalha(UUID eventId, String erro, int maxTentativas, LocalDateTime agora);

    /**
     * Recoloca um evento no outbox como pendente, preservando o {@code eventId}.
     *
     * @param eventId identidade do evento
     * @param agora   instante do reprocessamento
     */
    void reenfileirar(UUID eventId, LocalDateTime agora);
}
