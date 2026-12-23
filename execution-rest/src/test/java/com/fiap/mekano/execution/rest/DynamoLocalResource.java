package com.fiap.mekano.execution.rest;

import com.amazonaws.services.dynamodbv2.local.main.ServerRunner;
import com.amazonaws.services.dynamodbv2.local.server.DynamoDBProxyServer;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.Map;

/**
 * Sobe o DynamoDB Local em processo (sem Docker) e aponta o cliente da aplicação para ele. As
 * tabelas são criadas pela própria aplicação ({@code mekano.dynamodb.criar-tabelas=true} no perfil
 * de teste).
 */
public class DynamoLocalResource implements QuarkusTestResourceLifecycleManager {

    private DynamoDBProxyServer servidor;

    @Override
    public Map<String, String> start() {
        try {
            int porta;
            try (ServerSocket socket = new ServerSocket(0)) {
                porta = socket.getLocalPort();
            }
            servidor = ServerRunner.createServerFromCommandLineArgs(
                    new String[]{"-inMemory", "-port", Integer.toString(porta)});
            servidor.start();
            return Map.of("quarkus.dynamodb.endpoint-override", "http://localhost:" + porta);
        } catch (IOException ex) {
            throw new IllegalStateException("Falha ao reservar porta para o DynamoDB Local", ex);
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao iniciar o DynamoDB Local", ex);
        }
    }

    @Override
    public void stop() {
        if (servidor != null) {
            try {
                servidor.stop();
            } catch (Exception ex) {
                throw new IllegalStateException("Falha ao parar o DynamoDB Local", ex);
            }
        }
    }
}
