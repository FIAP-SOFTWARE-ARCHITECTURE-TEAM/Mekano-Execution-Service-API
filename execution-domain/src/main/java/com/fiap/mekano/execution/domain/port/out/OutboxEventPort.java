package com.fiap.mekano.execution.domain.port.out;

import com.fiap.mekano.execution.domain.model.OutboxEvent;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Porta do outbox de eventos de saída (DynamoDB {@code outbox_events}).
 *
 * <p>A inclusão de eventos pendentes é feita pela {@link PersistenciaTransacionalPort}, na mesma
 * transação da mudança de estado.</p>
 */
public interface OutboxEventPort {

    /**
     * Lista os eventos pendentes, do mais antigo para o mais novo ({@code gsi_pendentes}).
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
     * @return {@code true} quando o evento passou a {@code FAILED} (falha definitiva, RN-048)
     */
    boolean registrarFalha(UUID eventId, String erro, int maxTentativas, LocalDateTime agora);

    /**
     * Recoloca um evento no outbox como pendente, preservando o {@code eventId} (RN-008).
     *
     * @param eventId identidade do evento
     * @param agora   instante do reprocessamento
     * @throws com.fiap.mekano.execution.domain.exception.AppException {@code 404} quando o evento
     *         não existe
     */
    void reenfileirar(UUID eventId, LocalDateTime agora);
}
