package com.fiap.mekano.execution.infrastructure.dynamo;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.model.OutboxEvent;
import com.fiap.mekano.execution.domain.model.StatusOutboxEvent;
import com.fiap.mekano.execution.domain.port.out.OutboxEventPort;
import com.fiap.mekano.execution.domain.valueobject.Instantes;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.ReturnValue;
import software.amazon.awssdk.services.dynamodb.model.Update;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemResponse;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Outbox transacional no DynamoDB ({@code outbox_events}).
 *
 * <p>A inclusão acontece na mesma {@code TransactWriteItems} da mudança de estado
 * ({@link DynamoPersistenciaAdapter}). O relay lê só os pendentes pelo índice esparso
 * {@code gsi_pendentes} (PK {@code STATUS_PENDENTE}, SK {@code CREATED_AT}).</p>
 */
@ApplicationScoped
public class DynamoOutboxRepository implements OutboxEventPort {

    private final DynamoDbClient client;
    private final TabelasDynamo tabelas;
    private final long retencaoDias;

    /**
     * Cria o repositório.
     *
     * @param client       cliente DynamoDB
     * @param tabelas      nomes das tabelas
     * @param retencaoDias retenção, em dias, do evento publicado antes da expiração por TTL
     */
    @Inject
    public DynamoOutboxRepository(DynamoDbClient client,
                                  TabelasDynamo tabelas,
                                  @ConfigProperty(name = "mekano.dynamodb.outbox-retencao-dias",
                                          defaultValue = "7") long retencaoDias) {
        this.client = client;
        this.tabelas = tabelas;
        this.retencaoDias = Math.max(1, retencaoDias);
    }

    @Override
    public List<OutboxEvent> buscarPendentes(int limite) {
        var resposta = client.query(QueryRequest.builder()
                .tableName(tabelas.outboxEvents())
                .indexName(TabelasDynamo.GSI_PENDENTES)
                .keyConditionExpression("#pk = :pk")
                .expressionAttributeNames(Map.of("#pk", Attr.STATUS_PENDENTE))
                .expressionAttributeValues(Map.of(":pk", Attr.s(StatusOutboxEvent.PENDING.name())))
                .scanIndexForward(true)
                .limit(Math.max(1, limite))
                .build());
        return resposta.items().stream().map(ItemMapper::paraOutbox).toList();
    }

    @Override
    public Optional<OutboxEvent> buscarPorEventId(UUID eventId) {
        Map<String, AttributeValue> item = client.getItem(GetItemRequest.builder()
                        .tableName(tabelas.outboxEvents())
                        .key(chave(eventId))
                        .consistentRead(true)
                        .build())
                .item();
        return item == null || item.isEmpty() ? Optional.empty() : Optional.of(ItemMapper.paraOutbox(item));
    }

    @Override
    public void marcarPublicado(UUID eventId, LocalDateTime publicadoEm) {
        long ttl = publicadoEm.plusDays(retencaoDias).toEpochSecond(ZoneOffset.UTC);
        Map<String, AttributeValue> valores = new HashMap<>();
        valores.put(":publicado", Attr.s(StatusOutboxEvent.PUBLISHED.name()));
        valores.put(":em", Attr.s(Instantes.formatar(publicadoEm)));
        valores.put(":ttl", Attr.n(ttl));
        client.updateItem(UpdateItemRequest.builder()
                .tableName(tabelas.outboxEvents())
                .key(chave(eventId))
                .updateExpression("SET #st = :publicado, #pub = :em, #ttl = :ttl REMOVE #pend")
                .expressionAttributeNames(Map.of("#st", Attr.STATUS, "#pub", Attr.PUBLISHED_AT,
                        "#ttl", Attr.TTL, "#pend", Attr.STATUS_PENDENTE))
                .expressionAttributeValues(valores)
                .build());
    }

    @Override
    public boolean registrarFalha(UUID eventId, String erro, int maxTentativas, LocalDateTime agora) {
        // ADD atômico: duas falhas concorrentes nunca perdem uma tentativa (sem ler-e-gravar)
        Map<String, AttributeValue> valores = new HashMap<>();
        valores.put(":um", Attr.n(1));
        valores.put(":erro", Attr.s(erro == null || erro.isBlank() ? "erro desconhecido" : erro));
        UpdateItemResponse resposta;
        try {
            resposta = client.updateItem(UpdateItemRequest.builder()
                    .tableName(tabelas.outboxEvents())
                    .key(chave(eventId))
                    .conditionExpression("attribute_exists(#id)")
                    .updateExpression("ADD #att :um SET #err = :erro")
                    .expressionAttributeNames(Map.of("#id", Attr.EVENT_ID, "#att", Attr.ATTEMPTS,
                            "#err", Attr.LAST_ERROR))
                    .expressionAttributeValues(valores)
                    .returnValues(ReturnValue.UPDATED_NEW)
                    .build());
        } catch (ConditionalCheckFailedException ex) {
            throw AppException.naoEncontrado("Evento %s não existe no outbox".formatted(eventId));
        }
        int tentativas = Integer.parseInt(resposta.attributes().get(Attr.ATTEMPTS).n());
        boolean definitiva = tentativas >= maxTentativas;
        if (definitiva) {
            // idempotente: qualquer concorrente que alcance o limite grava o mesmo estado final
            client.updateItem(UpdateItemRequest.builder()
                    .tableName(tabelas.outboxEvents())
                    .key(chave(eventId))
                    .updateExpression("SET #st = :falhou REMOVE #pend")
                    .expressionAttributeNames(Map.of("#st", Attr.STATUS, "#pend", Attr.STATUS_PENDENTE))
                    .expressionAttributeValues(Map.of(":falhou", Attr.s(StatusOutboxEvent.FAILED.name())))
                    .build());
        }
        return definitiva;
    }

    @Override
    public void reenfileirar(UUID eventId, LocalDateTime agora) {
        Update update = atualizacaoReenfileirar(tabelas.outboxEvents(), eventId);
        try {
            client.updateItem(UpdateItemRequest.builder()
                    .tableName(update.tableName())
                    .key(update.key())
                    .conditionExpression(update.conditionExpression())
                    .updateExpression(update.updateExpression())
                    .expressionAttributeNames(update.expressionAttributeNames())
                    .expressionAttributeValues(update.expressionAttributeValues())
                    .build());
        } catch (ConditionalCheckFailedException ex) {
            throw AppException.naoEncontrado("Evento %s não existe no outbox".formatted(eventId));
        }
    }

    /**
     * Atualização que recoloca o evento como pendente; usada isolada ({@link #reenfileirar}) e
     * dentro da {@code TransactWriteItems} da mudança de execução ({@link DynamoPersistenciaAdapter}).
     *
     * @param tabela  tabela do outbox
     * @param eventId evento a reenfileirar
     * @return atualização condicionada à existência do evento
     */
    static Update atualizacaoReenfileirar(String tabela, UUID eventId) {
        return Update.builder()
                .tableName(tabela)
                .key(Map.of(Attr.EVENT_ID, Attr.s(eventId.toString())))
                .conditionExpression("attribute_exists(#id)")
                .updateExpression("SET #st = :pendente, #pend = :pendente, #att = :zero "
                        + "REMOVE #err, #pub, #ttl")
                .expressionAttributeNames(Map.of("#id", Attr.EVENT_ID, "#st", Attr.STATUS,
                        "#pend", Attr.STATUS_PENDENTE, "#att", Attr.ATTEMPTS,
                        "#err", Attr.LAST_ERROR, "#pub", Attr.PUBLISHED_AT, "#ttl", Attr.TTL))
                .expressionAttributeValues(Map.of(":pendente", Attr.s(StatusOutboxEvent.PENDING.name()),
                        ":zero", Attr.n(0)))
                .build();
    }

    private Map<String, AttributeValue> chave(UUID eventId) {
        return Map.of(Attr.EVENT_ID, Attr.s(eventId.toString()));
    }
}
