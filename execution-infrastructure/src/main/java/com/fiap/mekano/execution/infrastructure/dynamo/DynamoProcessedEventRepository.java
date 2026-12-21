package com.fiap.mekano.execution.infrastructure.dynamo;

import com.fiap.mekano.execution.domain.port.out.ProcessedEventPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;

import java.util.Map;
import java.util.UUID;

/**
 * Consulta da idempotência de entrada ({@code processed_events}: PK {@code EVENTO_ID}, TTL).
 */
@ApplicationScoped
public class DynamoProcessedEventRepository implements ProcessedEventPort {

    private final DynamoDbClient client;
    private final TabelasDynamo tabelas;

    /**
     * Cria o repositório.
     *
     * @param client  cliente DynamoDB
     * @param tabelas nomes das tabelas
     */
    @Inject
    public DynamoProcessedEventRepository(DynamoDbClient client, TabelasDynamo tabelas) {
        this.client = client;
        this.tabelas = tabelas;
    }

    @Override
    public boolean jaProcessado(UUID eventoId) {
        return client.getItem(GetItemRequest.builder()
                        .tableName(tabelas.processedEvents())
                        .key(Map.of(Attr.EVENTO_ID, Attr.s(eventoId.toString())))
                        .consistentRead(true)
                        .build())
                .hasItem();
    }
}
