package com.fiap.mekano.execution.rest;

import com.fiap.mekano.execution.domain.model.OutboxEvent;
import com.fiap.mekano.execution.domain.port.in.OutboxRelayUseCase;
import com.fiap.mekano.execution.domain.port.out.OutboxEventPort;
import com.fiap.mekano.execution.domain.port.out.OutboxPublisherPort;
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
 * Testes de integração do relay do outbox contra o DynamoDB Local.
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
        semearOutbox(OutboxEvent.pendente(eventId, UUID.randomUUID(), "ExecucaoFinalizada",
                        "{\"eventId\":\"" + eventId + "\"}", AGORA));
    }

    private java.util.List<String> statusDosEventos() {
        return itens("outbox_events").stream().map(i -> i.get("STATUS").s()).toList();
    }

    private int tentativas() {
        return Integer.parseInt(itens("outbox_events").get(0).get("ATTEMPTS").n());
    }

    private long publicadosAtPreenchidos() {
        return itens("outbox_events").stream().filter(i -> i.containsKey("PUBLISHED_AT")).count();
    }
}
