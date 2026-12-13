package com.fiap.mekano.execution.infrastructure.event;

import com.fiap.mekano.execution.domain.port.in.FinalizacaoMonitorUseCase;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

/**
 * Job opcional de reconciliação com o OS para finalizações pendentes ou em falha.
 */
@ApplicationScoped
public class ReconciliacaoJob {

    private static final Logger LOG = Logger.getLogger(ReconciliacaoJob.class);

    private final FinalizacaoMonitorUseCase finalizacaoMonitorUseCase;

    @ConfigProperty(name = "mekano.execution.reconciliacao-enabled", defaultValue = "false")
    boolean reconciliacaoEnabled;

    /**
     * Cria o job.
     *
     * @param finalizacaoMonitorUseCase monitor de finalizações
     */
    @Inject
    public ReconciliacaoJob(FinalizacaoMonitorUseCase finalizacaoMonitorUseCase) {
        this.finalizacaoMonitorUseCase = finalizacaoMonitorUseCase;
    }

    /**
     * Executa um ciclo de reconciliação.
     */
    @Scheduled(every = "{mekano.execution.reconciliacao-interval}",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void reconciliar() {
        if (!reconciliacaoEnabled) {
            return;
        }
        int alteradas = finalizacaoMonitorUseCase.reconciliar();
        if (alteradas > 0) {
            LOG.infof("ReconciliacaoJob alterou %d execução(ões)", alteradas);
        }
    }
}
