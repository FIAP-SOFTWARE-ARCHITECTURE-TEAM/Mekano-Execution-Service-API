package com.fiap.mekano.execution.infrastructure.event;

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
        SendMessageRequest request = SendMessageRequest.builder()
                .queueUrl(outboundQueueUrl)
                .messageBody(evento.payload())
                .messageGroupId(evento.aggregateId().toString())
                .messageDeduplicationId(evento.eventId().toString())
                .messageAttributes(Map.of("eventType", MessageAttributeValue.builder()
                        .dataType("String")
                        .stringValue(evento.eventType())
                        .build()))
                .build();
        try {
            sqsClient.get().sendMessage(request);
        } catch (SqsException ex) {
            throw AppException.indisponivel(Messages.osIndisponivel(evento.aggregateId()));
        }
    }
}
