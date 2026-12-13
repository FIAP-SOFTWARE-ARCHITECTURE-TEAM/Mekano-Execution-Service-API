package com.fiap.mekano.execution.infrastructure.event;

import com.fiap.mekano.execution.domain.port.in.FinalizacaoMonitorUseCase;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

/**
 * Job que verifica as finalizações pendentes e aplica timeout após N minutos.
 */
@ApplicationScoped
public class FinalizacaoTimeoutJob {

    private static final Logger LOG = Logger.getLogger(FinalizacaoTimeoutJob.class);

    private final FinalizacaoMonitorUseCase finalizacaoMonitorUseCase;

    @ConfigProperty(name = "mekano.execution.finalizacao-job-enabled", defaultValue = "true")
    boolean jobEnabled;

    /**
     * Cria o job.
     *
     * @param finalizacaoMonitorUseCase monitor de finalizações
     */
    @Inject
    public FinalizacaoTimeoutJob(FinalizacaoMonitorUseCase finalizacaoMonitorUseCase) {
        this.finalizacaoMonitorUseCase = finalizacaoMonitorUseCase;
    }

    /**
     * Executa um ciclo de verificação.
     */
    @Scheduled(every = "{mekano.execution.finalizacao-job-interval}",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void verificar() {
        if (!jobEnabled) {
            return;
        }
        int alteradas = finalizacaoMonitorUseCase.verificarPendentes();
        if (alteradas > 0) {
            LOG.infof("FinalizacaoTimeoutJob alterou %d execução(ões)", alteradas);
        }
    }
}
