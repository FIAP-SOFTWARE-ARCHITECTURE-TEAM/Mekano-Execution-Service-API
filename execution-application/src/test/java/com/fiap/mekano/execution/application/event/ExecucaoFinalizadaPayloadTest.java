package com.fiap.mekano.execution.application.event;

import com.fiap.mekano.execution.application.service.RelogioSistema;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.TimeZone;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ExecucaoFinalizadaPayloadTest {

    private static String json(LocalDateTime finalizadaEm, LocalDateTime occurredAt) {
        return new ExecucaoFinalizadaPayload(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                null, null, finalizadaEm, occurredAt).toJson();
    }

    @Test
    void publicaInstantesComZeSemFracaoDeSegundo() {
        String json = json(LocalDateTime.of(2026, 12, 12, 17, 30, 45, 987_654_321),
                LocalDateTime.of(2026, 12, 12, 18, 0, 1, 1));

        assertThat(json)
                .contains("\"finalizadaEm\":\"2026-12-12T17:30:45Z\"")
                .contains("\"occurredAt\":\"2026-12-12T18:00:01Z\"");
    }

    @Test
    void mantemOsSegundosQuandoSaoZero() {
        String json = json(LocalDateTime.of(2026, 12, 12, 17, 30), LocalDateTime.of(2026, 12, 12, 0, 0));

        assertThat(json)
                .contains("\"finalizadaEm\":\"2026-12-12T17:30:00Z\"")
                .contains("\"occurredAt\":\"2026-12-12T00:00:00Z\"");
    }

    @Test
    void relogioDoSistemaUsaUtcMesmoComFusoLocalDiferente() {
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("GMT-03:00"));

            LocalDateTime agora = new RelogioSistema().agora();

            assertThat(agora).isCloseTo(LocalDateTime.now(ZoneOffset.UTC),
                    org.assertj.core.api.Assertions.within(5, ChronoUnit.SECONDS));
        } finally {
            TimeZone.setDefault(original);
        }
    }
}
