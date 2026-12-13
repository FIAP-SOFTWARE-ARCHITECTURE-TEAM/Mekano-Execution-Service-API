package com.fiap.mekano.execution.infrastructure.event;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.model.OutboxEvent;
import jakarta.enterprise.inject.Instance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SqsException;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Testes do publicador SQS do outbox.
 */
@ExtendWith(MockitoExtension.class)
class SqsOutboxPublisherTest {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 12, 18, 0);
    private static final UUID EVENT_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID OS = UUID.fromString("77777777-7777-7777-7777-777777777777");

    @Mock
    private Instance<SqsClient> sqsClientInstance;
    @Mock
    private SqsClient sqsClient;

    private SqsOutboxPublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new SqsOutboxPublisher(sqsClientInstance);
        publisher.outboundQueueUrl = "http://localhost:4566/000000000000/os-inbound.fifo";
    }

    @Test
    void devePublicarComGroupIdDoAgregadoEDeduplicationPorEventId() {
        when(sqsClientInstance.get()).thenReturn(sqsClient);
        OutboxEvent evento = OutboxEvent.pendente(EVENT_ID, OS, "ExecucaoFinalizada",
                "{\"eventId\":\"x\"}", AGORA);

        publisher.publicar(evento);

        ArgumentCaptor<SendMessageRequest> request = ArgumentCaptor.forClass(SendMessageRequest.class);
        verify(sqsClient).sendMessage(request.capture());
        assertThat(request.getValue().queueUrl())
                .isEqualTo("http://localhost:4566/000000000000/os-inbound.fifo");
        assertThat(request.getValue().messageGroupId()).isEqualTo(OS.toString());
        assertThat(request.getValue().messageDeduplicationId()).isEqualTo(EVENT_ID.toString());
        assertThat(request.getValue().messageBody()).isEqualTo("{\"eventId\":\"x\"}");
        assertThat(request.getValue().messageAttributes().get("eventType").stringValue())
                .isEqualTo("ExecucaoFinalizada");
    }

    @Test
    void deveFalharQuandoFilaNaoConfigurada() {
        publisher.outboundQueueUrl = " ";
        OutboxEvent evento = OutboxEvent.pendente(EVENT_ID, OS, "ExecucaoFinalizada", "{}", AGORA);

        assertThatThrownBy(() -> publisher.publicar(evento))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(503);
    }

    @Test
    void deveTraduzirFalhaDoSqsParaIndisponivel() {
        when(sqsClientInstance.get()).thenReturn(sqsClient);
        when(sqsClient.sendMessage(any(SendMessageRequest.class)))
                .thenThrow(SqsException.builder().message("fora").build());
        OutboxEvent evento = OutboxEvent.pendente(EVENT_ID, OS, "ExecucaoFinalizada", "{}", AGORA);

        assertThatThrownBy(() -> publisher.publicar(evento))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(503);
    }
}
