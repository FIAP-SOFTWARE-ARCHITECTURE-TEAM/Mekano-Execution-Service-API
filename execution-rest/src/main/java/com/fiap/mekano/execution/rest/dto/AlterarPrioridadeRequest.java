package com.fiap.mekano.execution.rest.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Requisição de alteração de prioridade de um item da fila.
 */
@Getter
@Setter
@NoArgsConstructor
public class AlterarPrioridadeRequest {

    @NotNull(message = "prioridade é obrigatória")
    @Min(value = 0, message = "prioridade mínima é 0")
    @Max(value = 9, message = "prioridade máxima é 9")
    private Integer prioridade;

    @Size(max = 1000, message = "observacao deve ter no máximo 1000 caracteres")
    private String observacao;
}
