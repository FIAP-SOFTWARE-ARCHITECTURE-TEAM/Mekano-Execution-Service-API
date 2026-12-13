package com.fiap.mekano.execution.application.service;

import com.fiap.mekano.execution.domain.model.OutboxEvent;
import com.fiap.mekano.execution.domain.port.out.OutboxEventPort;
import com.fiap.mekano.execution.domain.port.out.OutboxPublisherPort;
import com.fiap.mekano.execution.domain.port.out.RelogioPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Testes do relay do outbox.
 */
@ExtendWith(MockitoExtension.class)
class OutboxRelayServiceTest {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 12, 18, 0);
    private static final UUID OS = UUID.fromString("77777777-7777-7777-7777-777777777777");

    @Mock
    private OutboxEventPort outboxEventPort;
    @Mock
    private OutboxPublisherPort outboxPublisherPort;
    @Mock
    private RelogioPort relogio;

    private OutboxRelayService service;

    @BeforeEach
    void setUp() {
        service = new OutboxRelayService(outboxEventPort, outboxPublisherPort, relogio, 20, 3);
    }

    @Test
    void devePublicarEMarcarEventosPendentes() {
        OutboxEvent primeiro = evento(UUID.randomUUID());
        OutboxEvent segundo = evento(UUID.randomUUID());
        when(outboxEventPort.buscarPendentes(20)).thenReturn(List.of(primeiro, segundo));
        when(relogio.agora()).thenReturn(AGORA);

        int publicados = service.publicarPendentes();

        assertThat(publicados).isEqualTo(2);
        verify(outboxPublisherPort).publicar(primeiro);
        verify(outboxPublisherPort).publicar(segundo);
        verify(outboxEventPort).marcarPublicado(primeiro.eventId(), AGORA);
        verify(outboxEventPort).marcarPublicado(segundo.eventId(), AGORA);
        verify(outboxEventPort, never()).registrarFalha(any(), anyString(), anyInt(), any());
    }

    @Test
    void deveRegistrarFalhaEProsseguirComOsDemaisEventos() {
        OutboxEvent falho = evento(UUID.randomUUID());
        OutboxEvent ok = evento(UUID.randomUUID());
        when(outboxEventPort.buscarPendentes(20)).thenReturn(List.of(falho, ok));
        when(relogio.agora()).thenReturn(AGORA);
        doThrow(new IllegalStateException("broker fora"))
                .when(outboxPublisherPort).publicar(falho);

        int publicados = service.publicarPendentes();

        assertThat(publicados).isEqualTo(1);
        verify(outboxEventPort).registrarFalha(falho.eventId(), "broker fora", 3, AGORA);
        verify(outboxEventPort).marcarPublicado(ok.eventId(), AGORA);
        verify(outboxEventPort, never()).marcarPublicado(eq(falho.eventId()), any());
    }

    @Test
    void deveRegistrarErroComMensagemNulaUsandoNomeDaExcecao() {
        OutboxEvent falho = evento(UUID.randomUUID());
        when(outboxEventPort.buscarPendentes(20)).thenReturn(List.of(falho));
        when(relogio.agora()).thenReturn(AGORA);
        doThrow(new IllegalStateException())
                .when(outboxPublisherPort).publicar(falho);

        service.publicarPendentes();

        verify(outboxEventPort).registrarFalha(falho.eventId(), "IllegalStateException", 3, AGORA);
    }

    @Test
    void naoDeveFazerNadaSemEventosPendentes() {
        when(outboxEventPort.buscarPendentes(20)).thenReturn(List.of());

        int publicados = service.publicarPendentes();

        assertThat(publicados).isZero();
        verify(outboxPublisherPort, never()).publicar(any());
    }

    private OutboxEvent evento(UUID eventId) {
        return OutboxEvent.pendente(eventId, OS, "ExecucaoFinalizada", "{}", AGORA);
    }
}
