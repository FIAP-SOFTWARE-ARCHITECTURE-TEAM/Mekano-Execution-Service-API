package com.fiap.mekano.execution.infrastructure.dynamo;

/**
 * Nomes físicos das tabelas DynamoDB e dos índices (DATA_MODEL §2.5).
 *
 * <p>O prefixo é configurável ({@code mekano.dynamodb.table-prefix}); o produto tem um único
 * ambiente na AWS (ADR-023), então o padrão é vazio.</p>
 *
 * @param prefixo prefixo opcional dos nomes das tabelas
 */
public record TabelasDynamo(String prefixo) {

    /** Índice esparso da fila: PK {@code FILA_STATUS}, SK {@code FILA_ORDEM}. */
    public static final String GSI_FILA = "gsi_fila";

    /** Índice por status: PK {@code STATUS}, SK {@code ENTROU_EM}. */
    public static final String GSI_STATUS = "gsi_status";

    /** Índice por mecânico: PK {@code MECANICO_UUID}, SK {@code ENTROU_EM}. */
    public static final String GSI_MECANICO = "gsi_mecanico";

    /** Índice dos eventos pendentes do outbox: PK {@code STATUS_PENDENTE}, SK {@code CREATED_AT}. */
    public static final String GSI_PENDENTES = "gsi_pendentes";

    /**
     * Normaliza o prefixo nulo.
     */
    public TabelasDynamo {
        prefixo = prefixo == null ? "" : prefixo;
    }

    /**
     * Tabela das execuções (uma por OS).
     *
     * @return nome físico
     */
    public String execucoes() {
        return prefixo + "execucoes";
    }

    /**
     * Tabela do histórico imutável.
     *
     * @return nome físico
     */
    public String execucaoEventos() {
        return prefixo + "execucao_eventos";
    }

    /**
     * Tabela do outbox transacional.
     *
     * @return nome físico
     */
    public String outboxEvents() {
        return prefixo + "outbox_events";
    }

    /**
     * Tabela da idempotência de entrada.
     *
     * @return nome físico
     */
    public String processedEvents() {
        return prefixo + "processed_events";
    }
}
