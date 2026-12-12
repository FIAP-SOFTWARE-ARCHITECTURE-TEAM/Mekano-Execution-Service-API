package com.fiap.mekano.execution.rest.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * Requisição de finalização do diagnóstico.
 */
@Getter
@Setter
@NoArgsConstructor
public class FinalizarDiagnosticoRequest {

    @NotBlank(message = "descricao é obrigatória")
    @Size(max = 1000, message = "descricao deve ter no máximo 1000 caracteres")
    private String descricao;

    @Size(max = 100, message = "itens deve ter no máximo 100 elementos")
    private List<@Valid ItemDiagnosticoRequest> itens;

    @Size(max = 1000, message = "observacao deve ter no máximo 1000 caracteres")
    private String observacao;
}
