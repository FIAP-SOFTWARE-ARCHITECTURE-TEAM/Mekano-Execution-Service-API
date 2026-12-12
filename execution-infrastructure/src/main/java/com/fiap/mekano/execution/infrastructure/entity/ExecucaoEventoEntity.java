package com.fiap.mekano.execution.infrastructure.entity;

import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.OrigemEvento;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import com.fiap.mekano.execution.domain.model.TipoEventoExecucao;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Entidade JPA da tabela {@code execucao_eventos} (histórico append-only).
 */
@Entity
@Table(name = "execucao_eventos")
@Getter
@Setter
public class ExecucaoEventoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "uuid", nullable = false, unique = true)
    private UUID uuid;

    @Column(name = "execucao_uuid", nullable = false)
    private UUID execucaoUuid;

    @Column(name = "os_uuid", nullable = false)
    private UUID osUuid;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_evento", nullable = false, length = 60)
    private TipoEventoExecucao tipoEvento;

    @Enumerated(EnumType.STRING)
    @Column(name = "status_anterior", length = 40)
    private StatusExecucao statusAnterior;

    @Enumerated(EnumType.STRING)
    @Column(name = "status_novo", length = 40)
    private StatusExecucao statusNovo;

    @Enumerated(EnumType.STRING)
    @Column(name = "fase_anterior", length = 20)
    private FaseExecucao faseAnterior;

    @Enumerated(EnumType.STRING)
    @Column(name = "fase_nova", length = 20)
    private FaseExecucao faseNova;

    @Enumerated(EnumType.STRING)
    @Column(name = "origem", nullable = false, length = 30)
    private OrigemEvento origem;

    @Column(name = "observacao", length = 1000)
    private String observacao;

    @Column(name = "payload", columnDefinition = "TEXT")
    private String payload;

    @Column(name = "ocorrido_em", nullable = false)
    private LocalDateTime ocorridoEm;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /**
     * Preenche o instante de criação antes do insert.
     */
    @PrePersist
    public void antesDePersistir() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
