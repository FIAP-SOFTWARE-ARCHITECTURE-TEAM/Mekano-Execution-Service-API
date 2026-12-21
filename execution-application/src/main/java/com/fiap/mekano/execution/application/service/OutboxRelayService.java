package com.fiap.mekano.execution.application.service;

import com.fiap.mekano.execution.domain.model.OutboxEvent;
import com.fiap.mekano.execution.domain.port.in.OutboxRelayUseCase;
import com.fiap.mekano.execution.domain.port.out.MetricasFalhaPort;
import com.fiap.mekano.execution.domain.port.out.OutboxEventPort;
import com.fiap.mekano.execution.domain.port.out.OutboxPublisherPort;
import com.fiap.mekano.execution.domain.port.out.RelogioPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Relay do outbox: publica no broker os eventos pendentes gravados na transação de negócio.
 *
 * <p>Cada evento publicado é marcado como {@code PUBLISHED}. Em falha, as tentativas são
 * incrementadas e o evento é marcado como {@code FAILED} ao atingir o limite, exigindo
 * reprocessamento manual.</p>
 */
@ApplicationScoped
public class OutboxRelayService implements OutboxRelayUseCase {

    private static final Logger LOG = Logger.getLogger(OutboxRelayService.class);

    private final OutboxEventPort outboxEventPort;
    private final OutboxPublisherPort outboxPublisherPort;
    private final RelogioPort relogio;
    private final MetricasFalhaPort metricasFalha;
    private final int batchSize;
    private final int maxTentativas;

    /**
     * Cria o relay.
     *
     * @param outboxEventPort      porta de persistência do outbox
     * @param outboxPublisherPort  porta de publicação no broker
     * @param relogio              relógio de domínio
     * @param metricasFalha        métrica e log de falha definitiva (RN-048)
     * @param batchSize            quantidade máxima de eventos por ciclo
     * @param maxTentativas        tentativas antes de marcar {@code FAILED}
     */
    @Inject
    public OutboxRelayService(OutboxEventPort outboxEventPort,
                              OutboxPublisherPort outboxPublisherPort,
                              RelogioPort relogio,
                              MetricasFalhaPort metricasFalha,
                              @ConfigProperty(name = "mekano.events.outbox-batch-size",
                                      defaultValue = "20") int batchSize,
                              @ConfigProperty(name = "mekano.events.outbox-max-attempts",
                                      defaultValue = "10") int maxTentativas) {
        this.outboxEventPort = outboxEventPort;
        this.outboxPublisherPort = outboxPublisherPort;
        this.relogio = relogio;
        this.metricasFalha = metricasFalha;
        this.batchSize = Math.max(1, batchSize);
        this.maxTentativas = Math.max(1, maxTentativas);
    }

    @Override
    public int publicarPendentes() {
        List<OutboxEvent> pendentes = outboxEventPort.buscarPendentes(batchSize);
        int publicados = 0;
        for (OutboxEvent evento : pendentes) {
            try {
                outboxPublisherPort.publicar(evento);
                outboxEventPort.marcarPublicado(evento.eventId(), relogio.agora());
                publicados++;
            } catch (RuntimeException ex) {
                LocalDateTime agora = relogio.agora();
                LOG.warnf(ex, "Falha ao publicar evento %s do outbox (tentativa %d)",
                        evento.eventId(), evento.attempts() + 1);
                String motivo = mensagem(ex);
                boolean definitiva = outboxEventPort.registrarFalha(evento.eventId(), motivo,
                        maxTentativas, agora);
                if (definitiva) {
                    metricasFalha.registrarFalhaDefinitiva(MetricasFalhaPort.ORIGEM_OUTBOX,
                            evento.aggregateId(), evento.eventType(), motivo);
                }
            }
        }
        return publicados;
    }

    private String mensagem(RuntimeException ex) {
        String mensagem = ex.getMessage();
        return mensagem == null || mensagem.isBlank()
                ? ex.getClass().getSimpleName()
                : mensagem;
    }
}
