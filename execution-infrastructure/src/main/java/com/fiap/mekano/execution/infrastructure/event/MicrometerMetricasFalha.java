package com.fiap.mekano.execution.infrastructure.event;

import com.fiap.mekano.execution.domain.port.out.MetricasFalhaPort;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.util.UUID;

/**
 * Métrica Micrometer e log de erro das falhas definitivas de processamento (RN-048).
 *
 * <p>Contador {@code execution_falha_definitiva_total} com as tags {@code origem}
 * ({@code outbox} ou {@code dlq}) e {@code tipo}. A regra de alerta do Grafana está em
 * {@code observability/alerts/execution-falha-definitiva.yml}.</p>
 */
@ApplicationScoped
public class MicrometerMetricasFalha implements MetricasFalhaPort {

    /** Nome da métrica de falha definitiva. */
    public static final String METRICA = "execution_falha_definitiva_total";

    private static final Logger LOG = Logger.getLogger(MicrometerMetricasFalha.class);

    private final MeterRegistry registry;

    /**
     * Cria o adapter.
     *
     * @param registry registro de métricas
     */
    @Inject
    public MicrometerMetricasFalha(MeterRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void registrarFalhaDefinitiva(String origem, UUID osUuid, String tipoEvento, String motivo) {
        registry.counter(METRICA, "origem", origem, "tipo", tipoEvento == null ? "desconhecido" : tipoEvento)
                .increment();
        LOG.errorf("Falha definitiva de processamento: origem=%s osUuid=%s tipo=%s motivo=%s",
                origem, osUuid, tipoEvento, motivo);
    }
}
