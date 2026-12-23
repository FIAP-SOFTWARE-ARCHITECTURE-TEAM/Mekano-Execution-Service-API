package com.fiap.mekano.execution.infrastructure.event;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class MicrometerMetricasFalhaTest {

    @Test
    void deveIncrementarContadorPorOrigemETipo() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        MicrometerMetricasFalha metricas = new MicrometerMetricasFalha(registry);

        metricas.registrarFalhaDefinitiva("outbox", UUID.randomUUID(), "ExecucaoFinalizada", "sqs fora");
        metricas.registrarFalhaDefinitiva("outbox", UUID.randomUUID(), "ExecucaoFinalizada", "sqs fora");
        metricas.registrarFalhaDefinitiva("dlq", UUID.randomUUID(), null, "x");

        assertThat(registry.counter(MicrometerMetricasFalha.METRICA, "origem", "outbox", "tipo", "ExecucaoFinalizada")
                .count()).isEqualTo(2);
        assertThat(registry.counter(MicrometerMetricasFalha.METRICA, "origem", "dlq", "tipo", "desconhecido")
                .count()).isEqualTo(1);
    }
}
