package com.fiap.mekano.execution.infrastructure.event;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fiap.mekano.execution.domain.event.EventoDesconhecido;
import com.fiap.mekano.execution.domain.event.EventoOs;
import com.fiap.mekano.execution.domain.event.OrdemDeServicoCriadaEvento;
import com.fiap.mekano.execution.domain.event.OsCanceladaEvento;
import com.fiap.mekano.execution.domain.event.OsExecucaoIniciadaEvento;
import com.fiap.mekano.execution.domain.event.OsFinalizadaEvento;
import com.fiap.mekano.execution.domain.event.OsTransitionedEvento;
import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.exception.Messages;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Converte o corpo de uma mensagem SQS em um {@link EventoOs}.
 *
 * <p>Aceita os dois formatos previstos: JSON cru ({@code RawMessageDelivery=true}) e envelope
 * SNS ({@code RawMessageDelivery=false}). O tipo do evento é resolvido, nesta ordem, pelo
 * atributo SQS, pelo atributo do envelope SNS e pelo campo {@code eventType} do payload.</p>
 */
@ApplicationScoped
public class OsEventParser {

    private final ObjectMapper objectMapper;

    /**
     * Cria o parser.
     *
     * @param objectMapper mapper JSON
     */
    @Inject
    public OsEventParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * Interpreta o corpo e os atributos de uma mensagem.
     *
     * @param corpo      corpo da mensagem SQS
     * @param atributos  atributos da mensagem SQS (nome → valor)
     * @return evento tipado ou {@link EventoDesconhecido}
     * @throws AppException quando a mensagem é inválida
     */
    public EventoOs parse(String corpo, Map<String, String> atributos) {
        if (corpo == null || corpo.isBlank()) {
            throw AppException.requisicaoInvalida(Messages.eventoInvalido("corpo vazio"));
        }

        JsonNode raiz;
        try {
            raiz = objectMapper.readTree(corpo);
        } catch (Exception ex) {
            throw AppException.requisicaoInvalida(Messages.eventoInvalido("JSON malformado"));
        }

        Map<String, String> atributosEfetivos = atributos == null ? Map.of() : new HashMap<>(atributos);
        JsonNode payload = raiz;
        if (ehEnvelopeSns(raiz)) {
            String mensagem = raiz.path("Message").asText(null);
            if (mensagem == null || mensagem.isBlank()) {
                throw AppException.requisicaoInvalida(Messages.eventoInvalido("envelope SNS sem Message"));
            }
            try {
                payload = objectMapper.readTree(mensagem);
            } catch (Exception ex) {
                throw AppException.requisicaoInvalida(Messages.eventoInvalido("Message do envelope não é JSON"));
            }
            extrairAtributosSns(raiz.path("MessageAttributes"), atributosEfetivos);
        }

        String tipo = resolverTipo(atributosEfetivos, payload);
        UUID eventId = uuid(payload, "eventId");
        if (eventId == null) {
            throw AppException.requisicaoInvalida(Messages.eventoInvalido("eventId ausente"));
        }
        UUID osUuid = exigirOsUuid(uuid(payload, "osUuid"));
        LocalDateTime occurredAt = data(payload, "occurredAt");

        return switch (tipo) {
            case OrdemDeServicoCriadaEvento.TIPO -> new OrdemDeServicoCriadaEvento(
                    eventId,
                    exigirOsUuid(osUuid),
                    uuid(payload, "clienteUuid"),
                    uuid(payload, "veiculoUuid"),
                    texto(payload, "descricaoProblema", "descricao"),
                    occurredAt);
            case OsTransitionedEvento.TIPO -> new OsTransitionedEvento(
                    eventId,
                    exigirOsUuid(osUuid),
                    texto(payload, "statusAnterior"),
                    texto(payload, "statusNovo"),
                    texto(payload, "observacao"),
                    occurredAt);
            case OsExecucaoIniciadaEvento.TIPO -> new OsExecucaoIniciadaEvento(
                    eventId,
                    exigirOsUuid(osUuid),
                    uuid(payload, "mecanicoUuid"),
                    texto(payload, "observacao"),
                    occurredAt);
            case OsFinalizadaEvento.TIPO -> new OsFinalizadaEvento(
                    eventId,
                    exigirOsUuid(osUuid),
                    uuid(payload, "clienteUuid"),
                    uuid(payload, "orcamentoUuid"),
                    decimal(payload, "valorTotal"),
                    occurredAt);
            case OsCanceladaEvento.TIPO -> new OsCanceladaEvento(
                    eventId,
                    exigirOsUuid(osUuid),
                    texto(payload, "motivo"),
                    occurredAt);
            default -> new EventoDesconhecido(eventId, osUuid, tipo, occurredAt);
        };
    }

    private boolean ehEnvelopeSns(JsonNode raiz) {
        return raiz.hasNonNull("Type")
                && "Notification".equalsIgnoreCase(raiz.path("Type").asText())
                && raiz.hasNonNull("Message");
    }

    private void extrairAtributosSns(JsonNode messageAttributes, Map<String, String> destino) {
        if (messageAttributes == null || !messageAttributes.isObject()) {
            return;
        }
        messageAttributes.fields().forEachRemaining(entrada -> {
            JsonNode valor = entrada.getValue().path("Value");
            if (!valor.isMissingNode() && !valor.isNull()) {
                destino.putIfAbsent(entrada.getKey(), valor.asText());
            }
        });
    }

    private String resolverTipo(Map<String, String> atributos, JsonNode payload) {
        String tipo = atributos.get("eventType");
        if (tipo == null || tipo.isBlank()) {
            tipo = texto(payload, "eventType", "event_type");
        }
        if (tipo == null || tipo.isBlank()) {
            throw AppException.requisicaoInvalida(Messages.eventoInvalido("eventType ausente"));
        }
        return tipo.trim();
    }

    private UUID exigirOsUuid(UUID osUuid) {
        if (osUuid == null) {
            throw AppException.requisicaoInvalida(Messages.eventoInvalido("osUuid ausente"));
        }
        return osUuid;
    }

    private UUID uuid(JsonNode node, String campo) {
        String valor = texto(node, campo);
        if (valor == null) {
            return null;
        }
        try {
            return UUID.fromString(valor);
        } catch (IllegalArgumentException ex) {
            throw AppException.requisicaoInvalida(Messages.eventoInvalido(campo + " inválido"));
        }
    }

    private String texto(JsonNode node, String... campos) {
        for (String campo : campos) {
            JsonNode valor = node.get(campo);
            if (valor != null && !valor.isNull()) {
                return valor.asText();
            }
        }
        return null;
    }

    private BigDecimal decimal(JsonNode node, String campo) {
        JsonNode valor = node.get(campo);
        if (valor == null || valor.isNull()) {
            return null;
        }
        return valor.isNumber() ? valor.decimalValue() : new BigDecimal(valor.asText());
    }

    private LocalDateTime data(JsonNode node, String campo) {
        String valor = texto(node, campo);
        if (valor == null || valor.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(valor);
        } catch (DateTimeParseException primeiroErro) {
            try {
                return OffsetDateTime.parse(valor).toLocalDateTime();
            } catch (DateTimeParseException segundoErro) {
                throw AppException.requisicaoInvalida(
                        Messages.eventoInvalido(campo + " em formato desconhecido: " + valor));
            }
        }
    }
}
