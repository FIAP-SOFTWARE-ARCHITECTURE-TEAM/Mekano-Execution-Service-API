package com.fiap.mekano.execution.infrastructure.dynamo;

import com.amazonaws.services.dynamodbv2.local.main.ServerRunner;
import com.amazonaws.services.dynamodbv2.local.server.DynamoDBProxyServer;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;

/**
 * DynamoDB Local em processo (sem Docker) para testar os adapters contra a API real do DynamoDB:
 * índices, expressões condicionais e {@code TransactWriteItems}.
 */
final class DynamoLocalSupport implements AutoCloseable {

    private final DynamoDBProxyServer servidor;
    final DynamoDbClient client;
    final TabelasDynamo tabelas = new TabelasDynamo("");

    DynamoLocalSupport() throws Exception {
        int porta = portaLivre();
        servidor = ServerRunner.createServerFromCommandLineArgs(
                new String[]{"-inMemory", "-port", Integer.toString(porta)});
        servidor.start();
        client = DynamoDbClient.builder()
                .endpointOverride(URI.create("http://localhost:" + porta))
                .region(Region.US_EAST_1)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")))
                .build();
        DynamoEsquema.criarTabelasSeAusentes(client, tabelas);
    }

    private static int portaLivre() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    @Override
    public void close() throws Exception {
        client.close();
        servidor.stop();
    }
}
