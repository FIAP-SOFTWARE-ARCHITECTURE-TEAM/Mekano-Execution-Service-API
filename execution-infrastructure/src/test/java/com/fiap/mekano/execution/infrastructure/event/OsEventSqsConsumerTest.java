package com.fiap.mekano.execution.infrastructure.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fiap.mekano.execution.domain.event.EventoOs;
import com.fiap.mekano.execution.domain.port.in.ProcessarEventoOsUseCase;
import com.fiap.mekano.execution.domain.port.in.ResultadoProcessamento;
import com.fiap.mekano.execution.domain.port.out.MetricasFalhaPort;
import jakarta.enterprise.inject.Instance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.MessageSystemAttributeName;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SqsException;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** RN-047-3 (mensagem inválida direto à DLQ) e RN-048-3 (falha definitiva gera métrica). */
class OsEventSqsConsumerTest {

    private static final UUID OS = UUID.fromString("77777777-7777-7777-7777-777777777777");

    private SqsClient sqs;
    private ProcessarEventoOsUseCase useCase;
    private MetricasFalhaPort metricas;
    private OsEventSqsConsumer consumer;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        sqs = mock(SqsClient.class);
        Instance<SqsClient> instancia = mock(Instance.class);
        when(instancia.get()).thenReturn(sqs);
        useCase = mock(ProcessarEventoOsUseCase.class);
        metricas = mock(MetricasFalhaPort.class);
        consumer = new OsEventSqsConsumer(instancia, new OsEventParser(new ObjectMapper()), useCase, metricas);
        consumer.inboundQueueUrl = "http://fila/execution-os-events.fifo";
        consumer.inboundDlqUrl = java.util.Optional.of("http://fila/execution-os-events-dlq.fifo");
        consumer.maxReceiveCount = 5;
    }

    private Message mensagem(String corpo, String receiveCount) {
        return Message.builder().messageId("m-1").receiptHandle("rh-1").body(corpo)
                .attributes(Map.of(MessageSystemAttributeName.APPROXIMATE_RECEIVE_COUNT, receiveCount,
                        MessageSystemAttributeName.MESSAGE_GROUP_ID, OS.toString()))
                .build();
    }

    private String json(String tipo) {
        return "{\"eventId\":\"%s\",\"eventType\":\"%s\",\"osUuid\":\"%s\"}".formatted(UUID.randomUUID(), tipo, OS);
    }

    @Test
    void deveProcessarEDeletarMensagemValida() {
        when(useCase.processar(any())).thenReturn(ResultadoProcessamento.PROCESSADO);

        consumer.processar(mensagem(json("OSCancelada"), "1"));

        verify(useCase).processar(any(EventoOs.class));
        verify(sqs).deleteMessage(any(DeleteMessageRequest.class));
        verify(sqs, never()).sendMessage(any(SendMessageRequest.class));
    }

    @Test
    void deveEnviarMensagemIlegivelDiretoParaDlqSemReentrega() {
        consumer.processar(mensagem("{nao-e-json", "1"));

        ArgumentCaptor<SendMessageRequest> envio = ArgumentCaptor.forClass(SendMessageRequest.class);
        verify(sqs).sendMessage(envio.capture());
        assertThat(envio.getValue().queueUrl()).isEqualTo(consumer.inboundDlqUrl.orElseThrow());
        assertThat(envio.getValue().messageBody()).isEqualTo("{nao-e-json");
        assertThat(envio.getValue().messageGroupId()).isEqualTo(OS.toString());
        assertThat(envio.getValue().messageDeduplicationId()).isEqualTo("m-1");
        verify(sqs).deleteMessage(any(DeleteMessageRequest.class));
        verify(useCase, never()).processar(any());
    }

    @Test
    void deveEnviarMensagemSemEventIdOuOsUuidParaDlq() {
        consumer.processar(mensagem("{\"eventType\":\"OSCancelada\",\"osUuid\":\"" + OS + "\"}", "1"));
        consumer.processar(mensagem("{\"eventId\":\"" + UUID.randomUUID() + "\",\"eventType\":\"OSCancelada\"}", "1"));

        verify(sqs, org.mockito.Mockito.times(2)).sendMessage(any(SendMessageRequest.class));
        verify(useCase, never()).processar(any());
    }

    @Test
    void naoDeveDeletarMensagemInvalidaQuandoDlqNaoEstaConfigurada() {
        consumer.inboundDlqUrl = java.util.Optional.empty();

        consumer.processar(mensagem("{nao-e-json", "1"));

        verify(sqs, never()).sendMessage(any(SendMessageRequest.class));
        verify(sqs, never()).deleteMessage(any(DeleteMessageRequest.class));
    }

    @Test
    void naoDeveDeletarMensagemInvalidaQuandoEnvioParaDlqFalha() {
        doThrow(SqsException.builder().message("fora").build()).when(sqs).sendMessage(any(SendMessageRequest.class));

        consumer.processar(mensagem("{nao-e-json", "1"));

        verify(sqs, never()).deleteMessage(any(DeleteMessageRequest.class));
    }

    @Test
    void deveManterMensagemNaFilaQuandoProcessamentoFalhaSemMetricaAntesDoLimite() {
        when(useCase.processar(any())).thenThrow(new IllegalStateException("dynamo fora"));

        consumer.processar(mensagem(json("OSCancelada"), "2"));

        verify(sqs, never()).deleteMessage(any(DeleteMessageRequest.class));
        verify(metricas, never()).registrarFalhaDefinitiva(any(), any(), any(), any());
    }

    @Test
    void deveRegistrarMetricaNaUltimaEntregaAntesDaDlq() {
        when(useCase.processar(any())).thenThrow(new IllegalStateException("dynamo fora"));

        consumer.processar(mensagem(json("OSCancelada"), "5"));

        verify(metricas).registrarFalhaDefinitiva(eq(MetricasFalhaPort.ORIGEM_DLQ), eq(OS), eq("OSCancelada"),
                eq("dynamo fora"));
        verify(sqs, never()).deleteMessage(any(DeleteMessageRequest.class));
    }

    @SuppressWarnings("unchecked")
    @Test
    void naoDeveAbortarOLoteQuandoOParseFalhaComExcecaoInesperada() {
        OsEventParser parserQuebrado = mock(OsEventParser.class);
        when(parserQuebrado.parse(any(), any()))
                .thenThrow(new IllegalStateException("falha inesperada"))
                .thenThrow(com.fiap.mekano.execution.domain.exception.AppException.indisponivel("fora"))
                .thenReturn(new com.fiap.mekano.execution.domain.event.OsCanceladaEvento(
                        UUID.randomUUID(), OS, "motivo", java.time.LocalDateTime.now()));
        Instance<SqsClient> instancia = mock(Instance.class);
        when(instancia.get()).thenReturn(sqs);
        OsEventSqsConsumer lote = new OsEventSqsConsumer(instancia, parserQuebrado, useCase, metricas);
        lote.inboundQueueUrl = "http://fila/execution-os-events.fifo";
        lote.consumerEnabled = true;
        lote.maxReceiveCount = 5;
        when(sqs.receiveMessage(any(software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest.class)))
                .thenReturn(software.amazon.awssdk.services.sqs.model.ReceiveMessageResponse.builder()
                        .messages(mensagem("x", "1"), mensagem("y", "1"), mensagem("z", "1")).build());
        when(useCase.processar(any())).thenReturn(ResultadoProcessamento.PROCESSADO);

        lote.poll();

        verify(useCase).processar(any(EventoOs.class));
        verify(sqs, org.mockito.Mockito.times(1)).deleteMessage(any(DeleteMessageRequest.class));
    }
}
