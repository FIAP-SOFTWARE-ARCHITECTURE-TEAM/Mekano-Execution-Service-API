package com.fiap.mekano.execution.infrastructure.event;

import com.fiap.mekano.execution.domain.event.EventoOs;
import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.port.in.ProcessarEventoOsUseCase;
import com.fiap.mekano.execution.domain.port.out.MetricasFalhaPort;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;
import org.jboss.logging.MDC;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;
import software.amazon.awssdk.services.sqs.model.MessageSystemAttributeName;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SqsException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Consumer SQS FIFO dos eventos publicados pelo OS Service.
 *
 * <p>Faz polling a cada {@code mekano.events.sqs-poll-interval} (5s por padrão). Em sucesso,
 * deleta a mensagem. A idempotência por {@code eventId} é responsabilidade do
 * {@link ProcessarEventoOsUseCase}.</p>
 *
 * <p><strong>Mensagem inválida (RN-047, ERR-015):</strong> JSON ilegível, sem {@code eventId} ou
 * sem {@code osUuid} vai <em>direto</em> à DLQ ({@code mekano.events.inbound-dlq-url}), com log do
 * motivo e sem novas entregas. <strong>Falha de processamento:</strong> a mensagem fica na fila
 * para reentrega; na última entrega antes do redrive ({@code mekano.events.max-receive-count}) a
 * falha é contada como definitiva e gera métrica e log (RN-048).</p>
 */
@ApplicationScoped
public class OsEventSqsConsumer {

    private static final Logger LOG = Logger.getLogger(OsEventSqsConsumer.class);

    private static final String GRUPO_MENSAGEM_INVALIDA = "mensagem-invalida";

    private final Instance<SqsClient> sqsClient;
    private final OsEventParser parser;
    private final ProcessarEventoOsUseCase processarEventoUseCase;
    private final MetricasFalhaPort metricasFalha;

    @ConfigProperty(name = "mekano.events.consumer-enabled", defaultValue = "false")
    boolean consumerEnabled;

    @ConfigProperty(name = "mekano.events.inbound-queue-url", defaultValue = "")
    String inboundQueueUrl;

    @ConfigProperty(name = "mekano.events.inbound-dlq-url")
    Optional<String> inboundDlqUrl = Optional.empty();

    @ConfigProperty(name = "mekano.events.max-receive-count", defaultValue = "5")
    int maxReceiveCount;

    @ConfigProperty(name = "mekano.events.receive-max-messages", defaultValue = "10")
    int receiveMaxMessages;

    @ConfigProperty(name = "mekano.events.wait-time-seconds", defaultValue = "2")
    int waitTimeSeconds;

    private final AtomicBoolean avisoConfiguracao = new AtomicBoolean(false);

    /**
     * Cria o consumer.
     *
     * @param sqsClient              cliente SQS (resolvido sob demanda)
     * @param parser                 conversor de mensagem em evento de domínio
     * @param processarEventoUseCase caso de uso de processamento idempotente
     * @param metricasFalha          métrica e log de falha definitiva (RN-048)
     */
    @Inject
    public OsEventSqsConsumer(Instance<SqsClient> sqsClient,
                              OsEventParser parser,
                              ProcessarEventoOsUseCase processarEventoUseCase,
                              MetricasFalhaPort metricasFalha) {
        this.sqsClient = sqsClient;
        this.parser = parser;
        this.processarEventoUseCase = processarEventoUseCase;
        this.metricasFalha = metricasFalha;
    }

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
                .messageSystemAttributeNames(MessageSystemAttributeName.ALL)
                .build();
        return client.receiveMessage(request).messages();
    }

    /**
     * Processa uma mensagem: inválida vai direto à DLQ; válida é aplicada e deletada; falha
     * mantém a mensagem na fila.
     *
     * @param mensagem mensagem recebida do SQS
     */
    void processar(Message mensagem) {
        String correlacao = correlacaoDe(mensagem);
        MDC.put("correlationId", correlacao);
        try {
            processarMensagem(mensagem);
        } finally {
            MDC.remove("correlationId");
        }
    }

    private String correlacaoDe(Message mensagem) {
        Map<String, MessageAttributeValue> atributos = mensagem.messageAttributes();
        if (atributos != null) {
            for (String chave : List.of("X-Correlation-Id", "correlationId")) {
                MessageAttributeValue valor = atributos.get(chave);
                if (valor != null && valor.stringValue() != null && valor.stringValue().matches("[A-Za-z0-9._-]{1,64}")) {
                    return valor.stringValue();
                }
            }
        }
        return mensagem.messageId() == null ? UUID.randomUUID().toString() : mensagem.messageId();
    }

    private void processarMensagem(Message mensagem) {
        EventoOs evento;
        try {
            evento = parser.parse(mensagem.body(), atributos(mensagem));
        } catch (AppException ex) {
            if (ex.getStatus() == 400) {
                enviarDiretoParaDlq(mensagem, ex.getMessage());
                return;
            }
            // falha inesperada no parse: não aborta o lote; a mensagem segue o redrive normal
            LOG.errorf(ex, "Falha inesperada ao interpretar a mensagem %s; mantida na fila para reentrega",
                    mensagem.messageId());
            return;
        } catch (RuntimeException ex) {
            LOG.errorf(ex, "Falha inesperada ao interpretar a mensagem %s; mantida na fila para reentrega",
                    mensagem.messageId());
            return;
        }

        try {
            processarEventoUseCase.processar(evento);
            deletar(mensagem);
        } catch (Exception ex) {
            LOG.errorf(ex, "Falha ao processar mensagem %s (osUuid=%s, tipo=%s); mantida na fila para reentrega",
                    mensagem.messageId(), evento.osUuid(), evento.tipo());
            if (ultimaEntrega(mensagem)) {
                metricasFalha.registrarFalhaDefinitiva(MetricasFalhaPort.ORIGEM_DLQ, evento.osUuid(),
                        evento.tipo(), ex.getMessage());
            }
        }
    }

    private void enviarDiretoParaDlq(Message mensagem, String motivo) {
        LOG.errorf("Mensagem inválida %s enviada direto à DLQ, sem reentrega (ERR-015): %s",
                mensagem.messageId(), motivo);
        if (inboundDlqUrl.filter(url -> !url.isBlank()).isEmpty()) {
            LOG.errorf("mekano.events.inbound-dlq-url não configurada; a mensagem %s fica na fila e segue a "
                    + "política de redrive", mensagem.messageId());
            return;
        }
        try {
            String grupo = mensagem.attributes() == null
                    ? null
                    : mensagem.attributes().get(MessageSystemAttributeName.MESSAGE_GROUP_ID);
            sqsClient.get().sendMessage(SendMessageRequest.builder()
                    .queueUrl(inboundDlqUrl.orElseThrow())
                    .messageBody(mensagem.body() == null ? "" : mensagem.body())
                    .messageGroupId(grupo == null ? GRUPO_MENSAGEM_INVALIDA : grupo)
                    .messageDeduplicationId(mensagem.messageId() == null
                            ? UUID.randomUUID().toString()
                            : mensagem.messageId())
                    .build());
            deletar(mensagem);
        } catch (SqsException ex) {
            LOG.errorf(ex, "Falha ao enviar a mensagem inválida %s à DLQ; mantida na fila", mensagem.messageId());
        }
    }

    private boolean ultimaEntrega(Message mensagem) {
        if (mensagem.attributes() == null) {
            return false;
        }
        String contagem = mensagem.attributes().get(MessageSystemAttributeName.APPROXIMATE_RECEIVE_COUNT);
        if (contagem == null) {
            return false;
        }
        try {
            return Integer.parseInt(contagem) >= Math.max(1, maxReceiveCount);
        } catch (NumberFormatException ex) {
            return false;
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
