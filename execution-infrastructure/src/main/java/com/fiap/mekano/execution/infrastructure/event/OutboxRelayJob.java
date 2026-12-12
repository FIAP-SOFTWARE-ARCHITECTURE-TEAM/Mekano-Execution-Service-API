package com.fiap.mekano.execution.infrastructure.event;

import com.fiap.mekano.execution.domain.port.in.OutboxRelayUseCase;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Job que publica os eventos pendentes do outbox em {@code os-inbound.fifo}.
 */
@ApplicationScoped
public class OutboxRelayJob {

    private static final Logger LOG = Logger.getLogger(OutboxRelayJob.class);

    private final OutboxRelayUseCase outboxRelayUseCase;

    @ConfigProperty(name = "mekano.events.relay-enabled", defaultValue = "false")
    boolean relayEnabled;

    @ConfigProperty(name = "mekano.events.outbound-queue-url", defaultValue = "")
    String outboundQueueUrl;

    private final AtomicBoolean avisoConfiguracao = new AtomicBoolean(false);

    /**
     * Cria o job.
     *
     * @param outboxRelayUseCase caso de uso do relay
     */
    @Inject
    public OutboxRelayJob(OutboxRelayUseCase outboxRelayUseCase) {
        this.outboxRelayUseCase = outboxRelayUseCase;
    }

    /**
     * Executa um ciclo de publicação.
     */
    @Scheduled(every = "{mekano.events.outbox-interval}",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void relay() {
        if (!relayEnabled) {
            return;
        }
        if (outboundQueueUrl == null || outboundQueueUrl.isBlank()) {
            if (avisoConfiguracao.compareAndSet(false, true)) {
                LOG.warn("Relay habilitado sem mekano.events.outbound-queue-url; publicação ignorada");
            }
            return;
        }
        int publicados = outboxRelayUseCase.publicarPendentes();
        if (publicados > 0) {
            LOG.infof("Outbox relay publicou %d evento(s)", publicados);
        }
    }
}
