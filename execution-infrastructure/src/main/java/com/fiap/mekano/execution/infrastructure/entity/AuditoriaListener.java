package com.fiap.mekano.execution.infrastructure.entity;

import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;

import java.time.LocalDateTime;

/**
 * Preenche os campos de auditoria.
 *
 * <p>TODO Sprint 4: obter o usuário autenticado (JWT) em vez de {@code system}.</p>
 */
public class AuditoriaListener {

    private static final String USUARIO_SISTEMA = "system";

    /**
     * Preenche criação e atualização antes do insert.
     *
     * @param entidade entidade gerenciada
     */
    @PrePersist
    public void antesDePersistir(BaseEntity entidade) {
        LocalDateTime agora = LocalDateTime.now();
        if (entidade.getCreatedAt() == null) {
            entidade.setCreatedAt(agora);
        }
        if (entidade.getCreatedBy() == null) {
            entidade.setCreatedBy(USUARIO_SISTEMA);
        }
        entidade.setUpdatedAt(agora);
        if (entidade.getUpdatedBy() == null) {
            entidade.setUpdatedBy(USUARIO_SISTEMA);
        }
    }

    /**
     * Preenche atualização antes do update.
     *
     * @param entidade entidade gerenciada
     */
    @PreUpdate
    public void antesDeAtualizar(BaseEntity entidade) {
        entidade.setUpdatedAt(LocalDateTime.now());
        entidade.setUpdatedBy(USUARIO_SISTEMA);
    }
}
