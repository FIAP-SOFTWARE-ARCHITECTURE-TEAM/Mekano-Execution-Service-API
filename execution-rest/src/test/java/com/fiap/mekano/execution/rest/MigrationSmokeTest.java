package com.fiap.mekano.execution.rest;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Smoke test das migrations Flyway V1–V4 contra H2 em modo PostgreSQL.
 */
@QuarkusTest
class MigrationSmokeTest {

    @Inject
    EntityManager entityManager;

    @Test
    void deveAplicarAsQuatroMigrations() {
        Number versoes = (Number) entityManager
                .createNativeQuery("select count(*) from \"flyway_schema_history\" where success = true")
                .getSingleResult();

        assertThat(versoes.intValue()).isGreaterThanOrEqualTo(4);
    }

    @Test
    void deveCriarAsTabelasDoServico() {
        for (String tabela : List.of("execucoes", "execucao_eventos", "processed_events", "outbox_events")) {
            Number existentes = (Number) entityManager
                    .createNativeQuery("select count(*) from information_schema.tables where lower(table_name) = ?1")
                    .setParameter(1, tabela)
                    .getSingleResult();
            assertThat(existentes.intValue())
                    .as("tabela %s deve existir", tabela)
                    .isEqualTo(1);
        }
    }
}
