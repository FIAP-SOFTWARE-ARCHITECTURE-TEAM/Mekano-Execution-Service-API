package com.fiap.mekano.execution.infrastructure.entity;

import com.fiap.mekano.execution.domain.model.FaseExecucao;
import com.fiap.mekano.execution.domain.model.StatusExecucao;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Entidade JPA da tabela {@code execucoes}.
 */
@Entity
@Table(name = "execucoes")
@Getter
@Setter
public class ExecucaoEntity extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "uuid", nullable = false, unique = true)
    private UUID uuid;

    @Column(name = "os_uuid", nullable = false, unique = true)
    private UUID osUuid;

    @Column(name = "cliente_uuid", nullable = false)
    private UUID clienteUuid;

    @Column(name = "veiculo_uuid", nullable = false)
    private UUID veiculoUuid;

    @Column(name = "descricao_problema", nullable = false, length = 1000)
    private String descricaoProblema;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 40)
    private StatusExecucao status;

    @Enumerated(EnumType.STRING)
    @Column(name = "fase", nullable = false, length = 20)
    private FaseExecucao fase;

    @Enumerated(EnumType.STRING)
    @Column(name = "status_anterior_pausa", length = 40)
    private StatusExecucao statusAnteriorPausa;

    @Column(name = "prioridade", nullable = false)
    private Integer prioridade;

    @Column(name = "mecanico_uuid")
    private UUID mecanicoUuid;

    @Column(name = "motivo_pausa", length = 255)
    private String motivoPausa;

    @Column(name = "ultima_observacao", length = 1000)
    private String ultimaObservacao;

    @Column(name = "entrou_em", nullable = false)
    private LocalDateTime entrouEm;

    @Column(name = "diagnostico_iniciado_em")
    private LocalDateTime diagnosticoIniciadoEm;

    @Column(name = "diagnostico_finalizado_em")
    private LocalDateTime diagnosticoFinalizadoEm;

    @Column(name = "reparo_iniciado_em")
    private LocalDateTime reparoIniciadoEm;

    @Column(name = "finalizacao_solicitada_em")
    private LocalDateTime finalizacaoSolicitadaEm;

    @Column(name = "finalizada_em")
    private LocalDateTime finalizadaEm;

    @Column(name = "cancelada_em")
    private LocalDateTime canceladaEm;

    @Column(name = "motivo_cancelamento", length = 255)
    private String motivoCancelamento;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
