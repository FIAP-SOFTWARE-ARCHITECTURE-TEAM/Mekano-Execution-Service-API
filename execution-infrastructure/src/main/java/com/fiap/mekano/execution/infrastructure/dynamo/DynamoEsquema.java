package com.fiap.mekano.execution.infrastructure.dynamo;

import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeDefinition;
import software.amazon.awssdk.services.dynamodb.model.BillingMode;
import software.amazon.awssdk.services.dynamodb.model.CreateTableRequest;
import software.amazon.awssdk.services.dynamodb.model.GlobalSecondaryIndex;
import software.amazon.awssdk.services.dynamodb.model.KeySchemaElement;
import software.amazon.awssdk.services.dynamodb.model.KeyType;
import software.amazon.awssdk.services.dynamodb.model.Projection;
import software.amazon.awssdk.services.dynamodb.model.ProjectionType;
import software.amazon.awssdk.services.dynamodb.model.ResourceInUseException;
import software.amazon.awssdk.services.dynamodb.model.ScalarAttributeType;
import software.amazon.awssdk.services.dynamodb.model.TimeToLiveSpecification;
import software.amazon.awssdk.services.dynamodb.model.UpdateTimeToLiveRequest;

import java.util.List;

/**
 * Definição das 4 tabelas e dos índices do Execution (DATA_MODEL §2.5; RN-013-1 e RN-051-1).
 *
 * <p>É a fonte do esquema para desenvolvimento local e testes. Em AWS o provisionamento é do
 * Terraform em {@code terraform/database} (RN-050), que deve ser mantido em sincronia.</p>
 */
public final class DynamoEsquema {

    private DynamoEsquema() {
    }

    /**
     * Cria as tabelas que ainda não existem (idempotente).
     *
     * @param client  cliente DynamoDB
     * @param tabelas nomes das tabelas
     */
    public static void criarTabelasSeAusentes(DynamoDbClient client, TabelasDynamo tabelas) {
        criar(client, execucoes(tabelas), null);
        criar(client, eventos(tabelas), null);
        criar(client, outbox(tabelas), Attr.TTL);
        criar(client, processados(tabelas), Attr.TTL);
    }

    static CreateTableRequest execucoes(TabelasDynamo t) {
        return CreateTableRequest.builder()
                .tableName(t.execucoes())
                .billingMode(BillingMode.PAY_PER_REQUEST)
                .attributeDefinitions(
                        atributo(Attr.OS_UUID), atributo(Attr.FILA_STATUS), atributo(Attr.FILA_ORDEM),
                        atributo(Attr.STATUS), atributo(Attr.ENTROU_EM), atributo(Attr.MECANICO_UUID))
                .keySchema(chave(Attr.OS_UUID, KeyType.HASH))
                .globalSecondaryIndexes(
                        indice(TabelasDynamo.GSI_FILA, Attr.FILA_STATUS, Attr.FILA_ORDEM),
                        indice(TabelasDynamo.GSI_STATUS, Attr.STATUS, Attr.ENTROU_EM),
                        indice(TabelasDynamo.GSI_MECANICO, Attr.MECANICO_UUID, Attr.ENTROU_EM))
                .build();
    }

    static CreateTableRequest eventos(TabelasDynamo t) {
        return CreateTableRequest.builder()
                .tableName(t.execucaoEventos())
                .billingMode(BillingMode.PAY_PER_REQUEST)
                .attributeDefinitions(atributo(Attr.OS_UUID), atributo(Attr.OCORRIDO_EM_SEQ))
                .keySchema(chave(Attr.OS_UUID, KeyType.HASH), chave(Attr.OCORRIDO_EM_SEQ, KeyType.RANGE))
                .build();
    }

    static CreateTableRequest outbox(TabelasDynamo t) {
        return CreateTableRequest.builder()
                .tableName(t.outboxEvents())
                .billingMode(BillingMode.PAY_PER_REQUEST)
                .attributeDefinitions(atributo(Attr.EVENT_ID), atributo(Attr.STATUS_PENDENTE),
                        atributo(Attr.CREATED_AT))
                .keySchema(chave(Attr.EVENT_ID, KeyType.HASH))
                .globalSecondaryIndexes(
                        indice(TabelasDynamo.GSI_PENDENTES, Attr.STATUS_PENDENTE, Attr.CREATED_AT))
                .build();
    }

    static CreateTableRequest processados(TabelasDynamo t) {
        return CreateTableRequest.builder()
                .tableName(t.processedEvents())
                .billingMode(BillingMode.PAY_PER_REQUEST)
                .attributeDefinitions(atributo(Attr.EVENTO_ID))
                .keySchema(chave(Attr.EVENTO_ID, KeyType.HASH))
                .build();
    }

    private static void criar(DynamoDbClient client, CreateTableRequest request, String atributoTtl) {
        try {
            client.createTable(request);
        } catch (ResourceInUseException jaExiste) {
            return;
        }
        if (atributoTtl != null) {
            client.updateTimeToLive(UpdateTimeToLiveRequest.builder()
                    .tableName(request.tableName())
                    .timeToLiveSpecification(TimeToLiveSpecification.builder()
                            .enabled(true).attributeName(atributoTtl).build())
                    .build());
        }
    }

    private static AttributeDefinition atributo(String nome) {
        return AttributeDefinition.builder().attributeName(nome).attributeType(ScalarAttributeType.S).build();
    }

    private static KeySchemaElement chave(String nome, KeyType tipo) {
        return KeySchemaElement.builder().attributeName(nome).keyType(tipo).build();
    }

    private static GlobalSecondaryIndex indice(String nome, String pk, String sk) {
        return GlobalSecondaryIndex.builder()
                .indexName(nome)
                .keySchema(List.of(chave(pk, KeyType.HASH), chave(sk, KeyType.RANGE)))
                .projection(Projection.builder().projectionType(ProjectionType.ALL).build())
                .build();
    }
}
