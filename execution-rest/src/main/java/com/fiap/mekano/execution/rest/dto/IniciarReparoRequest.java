package com.fiap.mekano.execution.rest.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/**
 * Requisição de início do reparo.
 */
@Getter
@Setter
@NoArgsConstructor
public class IniciarReparoRequest {

    @NotNull(message = "mecanicoUuid é obrigatório")
    private UUID mecanicoUuid;

    @Size(max = 1000, message = "observacao deve ter no máximo 1000 caracteres")
    private String observacao;
}
