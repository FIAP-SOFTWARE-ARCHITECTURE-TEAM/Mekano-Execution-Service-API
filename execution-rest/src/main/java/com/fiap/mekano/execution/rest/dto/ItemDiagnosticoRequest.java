package com.fiap.mekano.execution.rest.dto;

import com.fiap.mekano.execution.domain.valueobject.TipoItemDiagnostico;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/**
 * Item (peça ou serviço) sugerido no diagnóstico.
 */
@Getter
@Setter
@NoArgsConstructor
public class ItemDiagnosticoRequest {

    @NotNull(message = "referenciaUuid é obrigatório")
    private UUID referenciaUuid;

    @NotNull(message = "tipo é obrigatório")
    private TipoItemDiagnostico tipo;

    @NotNull(message = "quantidade é obrigatória")
    @Min(value = 1, message = "quantidade deve ser maior que zero")
    private Integer quantidade;
}
