package com.fiap.mekano.execution.infrastructure.event;

import java.util.HashMap;
import com.fiap.mekano.execution.infrastructure.observability.Rastreamento;
import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.exception.Messages;
import com.fiap.mekano.execution.domain.model.OutboxEvent;
import com.fiap.mekano.execution.domain.port.out.OutboxPublisherPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SqsException;

import java.util.Map;

/**
 * Publica eventos do outbox em {@code os-inbound.fifo}.
 *
 * <p>A mensagem usa {@code MessageGroupId = aggregateId} (o {@code osUuid}) para preservar a
 * ordem por OS e {@code MessageDeduplicationId = eventId} para idempotência no SQS FIFO.</p>
 */
@ApplicationScoped
public class SqsOutboxPublisher implements OutboxPublisherPort {

    private final Instance<SqsClient> sqsClient;

    @ConfigProperty(name = "mekano.events.outbound-queue-url", defaultValue = "")
    String outboundQueueUrl;

    /**
     * Cria o publicador.
     *
     * @param sqsClient cliente SQS resolvido no momento da publicação
     */
    @Inject
    public SqsOutboxPublisher(Instance<SqsClient> sqsClient) {
        this.sqsClient = sqsClient;
    }

    @Override
    public void publicar(OutboxEvent evento) {
        if (outboundQueueUrl == null || outboundQueueUrl.isBlank()) {
            throw AppException.indisponivel(Messages.filaSaidaNaoConfigurada());
        }
        try {
            Rastreamento.publicar("os-inbound", evento.traceParent(), evento.correlationId(), rastreio -> {
                Map<String, MessageAttributeValue> atributos = new HashMap<>();
                atributos.put("eventType", texto(evento.eventType()));
                rastreio.forEach((nome, valor) -> atributos.put(nome, texto(valor)));
                sqsClient.get().sendMessage(SendMessageRequest.builder()
                        .queueUrl(outboundQueueUrl)
                        .messageBody(evento.payload())
                        .messageGroupId(evento.aggregateId().toString())
                        .messageDeduplicationId(evento.eventId().toString())
                        .messageAttributes(atributos)
                        .build());
            });
        } catch (SqsException ex) {
            throw AppException.indisponivel(Messages.osIndisponivel(evento.aggregateId()));
        }
    }

    private static MessageAttributeValue texto(String valor) {
        return MessageAttributeValue.builder().dataType("String").stringValue(valor).build();
    }
}
