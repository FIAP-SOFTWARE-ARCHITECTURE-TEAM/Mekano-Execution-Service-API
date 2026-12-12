package com.fiap.mekano.execution.infrastructure.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fiap.mekano.execution.domain.event.EventoDesconhecido;
import com.fiap.mekano.execution.domain.event.EventoOs;
import com.fiap.mekano.execution.domain.event.OrdemDeServicoCriadaEvento;
import com.fiap.mekano.execution.domain.event.OsCanceladaEvento;
import com.fiap.mekano.execution.domain.event.OsTransitionedEvento;
import com.fiap.mekano.execution.domain.exception.AppException;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OsEventParserTest {

    private static final String EVENT_ID = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";
    private static final String OS_UUID = "77777777-7777-7777-7777-777777777777";
    private static final String CLIENTE_UUID = "11111111-1111-1111-1111-111111111111";
    private static final String VEICULO_UUID = "22222222-2222-2222-2222-222222222222";

    private final OsEventParser parser = new OsEventParser(new ObjectMapper());

    @Test
    void deveInterpretarJsonCru() {
        String json = """
                {
                  "eventId": "%s",
                  "eventType": "OrdemDeServicoCriada",
                  "osUuid": "%s",
                  "clienteUuid": "%s",
                  "veiculoUuid": "%s",
                  "descricaoProblema": "Ruído ao frear",
                  "occurredAt": "2026-12-12T10:00:00"
                }
                """.formatted(EVENT_ID, OS_UUID, CLIENTE_UUID, VEICULO_UUID);

        EventoOs evento = parser.parse(json, Map.of());

        assertThat(evento).isInstanceOf(OrdemDeServicoCriadaEvento.class);
        assertThat(evento.eventId()).isEqualTo(UUID.fromString(EVENT_ID));
        assertThat(evento.osUuid()).isEqualTo(UUID.fromString(OS_UUID));
        assertThat(evento.tipo()).isEqualTo("OrdemDeServicoCriada");
        assertThat(((OrdemDeServicoCriadaEvento) evento).descricaoProblema()).isEqualTo("Ruído ao frear");
        assertThat(evento.occurredAt()).isNotNull();
    }

    @Test
    void deveInterpretarEnvelopeSns() {
        String envelope = """
                {
                  "Type": "Notification",
                  "MessageId": "00000000-0000-0000-0000-000000000000",
                  "TopicArn": "arn:aws:sns:us-east-1:000000000000:os-events.fifo",
                  "Message": "{\\"eventId\\":\\"%s\\",\\"eventType\\":\\"OsTransitioned\\",\\"osUuid\\":\\"%s\\",\\"statusAnterior\\":\\"RECEBIDA\\",\\"statusNovo\\":\\"EM_DIAGNOSTICO\\",\\"occurredAt\\":\\"2026-12-12T10:00:00\\"}",
                  "MessageAttributes": {
                    "eventType": { "Type": "String", "Value": "OsTransitioned" }
                  }
                }
                """.formatted(EVENT_ID, OS_UUID);

        EventoOs evento = parser.parse(envelope, Map.of());

        assertThat(evento).isInstanceOf(OsTransitionedEvento.class);
        assertThat(evento.tipo()).isEqualTo("OsTransitioned");
        assertThat(((OsTransitionedEvento) evento).statusNovo()).isEqualTo("EM_DIAGNOSTICO");
    }

    @Test
    void devePriorizarAtributoSqsDoEvento() {
        String json = """
                {"eventId":"%s","osUuid":"%s","motivo":"Cliente desistiu"}
                """.formatted(EVENT_ID, OS_UUID);

        EventoOs evento = parser.parse(json, Map.of("eventType", "OSCancelada"));

        assertThat(evento).isInstanceOf(OsCanceladaEvento.class);
        assertThat(((OsCanceladaEvento) evento).motivo()).isEqualTo("Cliente desistiu");
    }

    @Test
    void deveAceitarTimestampComOffset() {
        String json = """
                {"eventId":"%s","eventType":"OSCancelada","osUuid":"%s","occurredAt":"2026-12-12T10:00:00-03:00"}
                """.formatted(EVENT_ID, OS_UUID);

        EventoOs evento = parser.parse(json, Map.of());

        assertThat(evento.occurredAt()).isNotNull();
        assertThat(evento.occurredAt().getHour()).isEqualTo(10);
    }

    @Test
    void deveRetornarEventoDesconhecidoParaTipoNaoMapeado() {
        String json = """
                {"eventId":"%s","eventType":"EventoInexistente","osUuid":"%s"}
                """.formatted(EVENT_ID, OS_UUID);

        EventoOs evento = parser.parse(json, Map.of());

        assertThat(evento).isInstanceOf(EventoDesconhecido.class);
        assertThat(evento.tipo()).isEqualTo("EventoInexistente");
    }

    @Test
    void deveRejeitarEventoInvalidoSemEventId() {
        String json = """
                {"eventType":"OSCancelada","osUuid":"%s"}
                """.formatted(OS_UUID);

        assertThatThrownBy(() -> parser.parse(json, Map.of()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("eventId");
    }

    @Test
    void deveRejeitarEventoInvalidoSemEventType() {
        String json = """
                {"eventId":"%s","osUuid":"%s"}
                """.formatted(EVENT_ID, OS_UUID);

        assertThatThrownBy(() -> parser.parse(json, Map.of()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("eventType");
    }

    @Test
    void deveRejeitarJsonMalformado() {
        assertThatThrownBy(() -> parser.parse("{nao-e-json", Map.of()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("JSON");
    }

    @Test
    void deveRejeitarCorpoVazio() {
        assertThatThrownBy(() -> parser.parse(" ", Map.of()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("corpo vazio");
    }
}
