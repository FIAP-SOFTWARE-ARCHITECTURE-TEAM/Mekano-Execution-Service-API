package com.fiap.mekano.execution.application.service;

import com.fiap.mekano.execution.domain.model.OutboxEvent;
import com.fiap.mekano.execution.domain.model.StatusOutboxEvent;
import com.fiap.mekano.execution.domain.port.out.MetricasFalhaPort;
import com.fiap.mekano.execution.domain.port.out.OutboxPublisherPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class OutboxRelayServiceTest {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 12, 10, 0);

    private MemoriaExecucao memoria;
    private OutboxPublisherPort publisher;
    private MetricasFalhaPort metricas;
    private OutboxRelayService relay;

    @BeforeEach
    void setUp() {
        memoria = new MemoriaExecucao();
        publisher = mock(OutboxPublisherPort.class);
        metricas = mock(MetricasFalhaPort.class);
        relay = new OutboxRelayService(memoria, publisher, () -> AGORA, metricas, 10, 2);
    }

    private OutboxEvent evento() {
        OutboxEvent e = OutboxEvent.pendente(UUID.randomUUID(), UUID.randomUUID(), "ExecucaoFinalizada", "{}", AGORA);
        memoria.outbox.put(e.eventId(), e);
        return e;
    }

    @Test
    void devePublicarEMarcarComoPublicado() {
        OutboxEvent e = evento();

        assertThat(relay.publicarPendentes()).isEqualTo(1);

        assertThat(memoria.outbox.get(e.eventId()).status()).isEqualTo(StatusOutboxEvent.PUBLISHED);
        verify(metricas, never()).registrarFalhaDefinitiva(any(), any(), any(), any());
    }

    @Test
    void deveContarTentativaEManterPendenteAteOLimite() {
        OutboxEvent e = evento();
        doThrow(new IllegalStateException("sqs fora")).when(publisher).publicar(any());

        assertThat(relay.publicarPendentes()).isZero();

        OutboxEvent depois = memoria.outbox.get(e.eventId());
        assertThat(depois.status()).isEqualTo(StatusOutboxEvent.PENDING);
        assertThat(depois.attempts()).isEqualTo(1);
        verify(metricas, never()).registrarFalhaDefinitiva(any(), any(), any(), any());
    }

    @Test
    void deveMarcarFailedERegistrarMetricaAoEsgotarTentativas() {
        OutboxEvent e = evento();
        doThrow(new IllegalStateException("sqs fora")).when(publisher).publicar(any());

        relay.publicarPendentes();
        relay.publicarPendentes();

        assertThat(memoria.outbox.get(e.eventId()).status()).isEqualTo(StatusOutboxEvent.FAILED);
        verify(metricas).registrarFalhaDefinitiva(eq(MetricasFalhaPort.ORIGEM_OUTBOX), eq(e.aggregateId()),
                eq("ExecucaoFinalizada"), eq("sqs fora"));
        // FAILED não volta a ser publicado automaticamente.
        assertThat(relay.publicarPendentes()).isZero();
    }
}
