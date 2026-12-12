package com.fiap.mekano.execution.infrastructure.event;

import com.fiap.mekano.execution.domain.event.EventoOs;
import com.fiap.mekano.execution.domain.port.in.ProcessarEventoOsUseCase;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import software.amazon.awssdk.services.sqs.model.SqsException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Consumer SQS FIFO dos eventos publicados pelo OS Service.
 *
 * <p>Faz polling a cada {@code mekano.events.sqs-poll-interval} (5s por padrão). Em sucesso,
 * deleta a mensagem; em erro, mantém a mensagem na fila para reentrega e posterior DLQ
 * ({@code maxReceiveCount=5}). A idempotência por {@code eventId} é responsabilidade do
 * {@link ProcessarEventoOsUseCase}.</p>
 */
@ApplicationScoped
public class OsEventSqsConsumer {

    private static final Logger LOG = Logger.getLogger(OsEventSqsConsumer.class);

    private final Instance<SqsClient> sqsClient;
    private final OsEventParser parser;
    private final ProcessarEventoOsUseCase processarEventoUseCase;

    @ConfigProperty(name = "mekano.events.consumer-enabled", defaultValue = "false")
    boolean consumerEnabled;

    @ConfigProperty(name = "mekano.events.inbound-queue-url", defaultValue = "")
    String inboundQueueUrl;

    @ConfigProperty(name = "mekano.events.receive-max-messages", defaultValue = "10")
    int receiveMaxMessages;

    @ConfigProperty(name = "mekano.events.wait-time-seconds", defaultValue = "2")
    int waitTimeSeconds;

    private final AtomicBoolean avisoConfiguracao = new AtomicBoolean(false);

    /**
     * Cria o consumer.
     *
     * @param sqsClient        cliente SQS resolvido apenas quando o consumer está habilitado
     * @param parser           parser de eventos
     * @param processarEventoUseCase serviço de processamento idempotente
     */
    @Inject
    public OsEventSqsConsumer(Instance<SqsClient> sqsClient,
                              OsEventParser parser,
                              ProcessarEventoOsUseCase processarEventoUseCase) {
        this.sqsClient = sqsClient;
        this.parser = parser;
        this.processarEventoUseCase = processarEventoUseCase;
    }

    /**
     * Executa um ciclo de polling.
     */
    @Scheduled(every = "{mekano.events.sqs-poll-interval}",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void poll() {
        if (!consumerEnabled) {
            return;
        }
        if (inboundQueueUrl == null || inboundQueueUrl.isBlank()) {
            if (avisoConfiguracao.compareAndSet(false, true)) {
                LOG.warn("Consumer SQS habilitado sem mekano.events.inbound-queue-url; polling ignorado");
            }
            return;
        }

        List<Message> mensagens;
        try {
            mensagens = receber();
        } catch (SqsException ex) {
            LOG.errorf(ex, "Falha ao receber mensagens de %s", inboundQueueUrl);
            return;
        }

        for (Message mensagem : mensagens) {
            processar(mensagem);
        }
    }

    private List<Message> receber() {
        SqsClient client = sqsClient.get();
        ReceiveMessageRequest request = ReceiveMessageRequest.builder()
                .queueUrl(inboundQueueUrl)
                .maxNumberOfMessages(Math.max(1, Math.min(receiveMaxMessages, 10)))
                .waitTimeSeconds(Math.max(0, Math.min(waitTimeSeconds, 20)))
                .messageAttributeNames("All")
                .build();
        return client.receiveMessage(request).messages();
    }

    private void processar(Message mensagem) {
        try {
            EventoOs evento = parser.parse(mensagem.body(), atributos(mensagem));
            processarEventoUseCase.processar(evento);
            deletar(mensagem);
        } catch (Exception ex) {
            LOG.errorf(ex, "Falha ao processar mensagem %s; mantida na fila para reentrega",
                    mensagem.messageId());
        }
    }

    private void deletar(Message mensagem) {
        sqsClient.get().deleteMessage(DeleteMessageRequest.builder()
                .queueUrl(inboundQueueUrl)
                .receiptHandle(mensagem.receiptHandle())
                .build());
    }

    private Map<String, String> atributos(Message mensagem) {
        Map<String, String> atributos = new HashMap<>();
        Map<String, MessageAttributeValue> origem = mensagem.messageAttributes();
        if (origem != null) {
            origem.forEach((chave, valor) -> {
                if (valor != null && valor.stringValue() != null) {
                    atributos.put(chave, valor.stringValue());
                }
            });
        }
        return atributos;
    }
}
