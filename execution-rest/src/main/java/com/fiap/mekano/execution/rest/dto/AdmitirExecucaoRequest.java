package com.fiap.mekano.execution.rest.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/**
 * Requisição de admissão manual/idempotente de uma OS.
 */
@Getter
@Setter
@NoArgsConstructor
public class AdmitirExecucaoRequest {

    @NotNull(message = "osUuid é obrigatório")
    private UUID osUuid;

    @NotNull(message = "clienteUuid é obrigatório")
    private UUID clienteUuid;

    @NotNull(message = "veiculoUuid é obrigatório")
    private UUID veiculoUuid;

    @NotBlank(message = "descricaoProblema é obrigatório")
    @Size(max = 1000, message = "descricaoProblema deve ter no máximo 1000 caracteres")
    private String descricaoProblema;

    @Min(value = 0, message = "prioridade mínima é 0")
    @Max(value = 9, message = "prioridade máxima é 9")
    private Integer prioridade;

    @Size(max = 1000, message = "observacao deve ter no máximo 1000 caracteres")
    private String observacao;
}
