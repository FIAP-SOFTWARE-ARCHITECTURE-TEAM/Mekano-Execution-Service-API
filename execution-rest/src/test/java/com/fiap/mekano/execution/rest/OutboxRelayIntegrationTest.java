package com.fiap.mekano.execution.rest;

import com.fiap.mekano.execution.domain.model.OutboxEvent;
import com.fiap.mekano.execution.domain.port.in.OutboxRelayUseCase;
import com.fiap.mekano.execution.domain.port.out.OutboxEventPort;
import com.fiap.mekano.execution.domain.port.out.OutboxPublisherPort;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Testes de integração do relay do outbox contra o H2 em modo PostgreSQL.
 */
@QuarkusTest
class OutboxRelayIntegrationTest extends IntegracaoTestBase {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 12, 18, 0);

    @InjectMock
    OutboxPublisherPort outboxPublisherPort;

    @Inject
    OutboxRelayUseCase outboxRelayUseCase;

    @Inject
    OutboxEventPort outboxEventPort;

    @Test
    void devePublicarEMarcarEventosComoPublished() {
        semearEvento(UUID.randomUUID());
        semearEvento(UUID.randomUUID());

        int publicados = outboxRelayUseCase.publicarPendentes();

        assertThat(publicados).isEqualTo(2);
        verify(outboxPublisherPort, times(2)).publicar(any());
        assertThat(contar("outbox_events")).isEqualTo(2);
        assertThat(statusDosEventos()).containsOnly("PUBLISHED");
        assertThat(publicadosAtPreenchidos()).isEqualTo(2);
    }

    @Test
    void deveManterPendenteEIncrementarTentativasEmFalha() {
        semearEvento(UUID.randomUUID());
        doThrow(new IllegalStateException("broker fora")).when(outboxPublisherPort).publicar(any());

        int publicados = outboxRelayUseCase.publicarPendentes();

        assertThat(publicados).isZero();
        assertThat(statusDosEventos()).containsOnly("PENDING");
        assertThat(tentativas()).isEqualTo(1);
    }

    @Test
    void deveMarcarFailedAposEsgotarAsTentativas() {
        semearEvento(UUID.randomUUID());
        doThrow(new IllegalStateException("broker fora")).when(outboxPublisherPort).publicar(any());

        for (int i = 0; i < 10; i++) {
            outboxRelayUseCase.publicarPendentes();
        }

        assertThat(statusDosEventos()).containsOnly("FAILED");
        assertThat(tentativas()).isEqualTo(10);
    }

    private void semearEvento(UUID eventId) {
        QuarkusTransaction.requiringNew().run(() -> outboxEventPort.salvar(
                OutboxEvent.pendente(eventId, UUID.randomUUID(), "ExecucaoFinalizada",
                        "{\"eventId\":\"" + eventId + "\"}", AGORA)));
    }

    @SuppressWarnings("unchecked")
    private java.util.List<String> statusDosEventos() {
        return QuarkusTransaction.requiringNew().call(() -> (java.util.List<String>) entityManager
                .createNativeQuery("select status from outbox_events")
                .getResultList());
    }

    private int tentativas() {
        return QuarkusTransaction.requiringNew().call(() -> ((Number) entityManager
                .createNativeQuery("select attempts from outbox_events").getSingleResult()).intValue());
    }

    private long publicadosAtPreenchidos() {
        return QuarkusTransaction.requiringNew().call(() -> ((Number) entityManager
                .createNativeQuery("select count(*) from outbox_events where published_at is not null")
                .getSingleResult()).longValue());
    }
}
