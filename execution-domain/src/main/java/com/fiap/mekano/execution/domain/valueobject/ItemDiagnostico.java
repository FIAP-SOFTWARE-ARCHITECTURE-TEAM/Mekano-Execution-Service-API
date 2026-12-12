package com.fiap.mekano.execution.domain.valueobject;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.exception.Messages;

import java.util.UUID;

/**
 * Item sugerido no diagnóstico finalizado.
 *
 * <p>Representa uma peça ou serviço e a quantidade orçada; o Execution apenas repassa ao OS e
 * registra no histórico local, sem consultar o Registry nem o Supplies.</p>
 *
 * @param referenciaUuid identificador da peça/serviço no catálogo
 * @param tipo           tipo do item
 * @param quantidade     quantidade solicitada
 */
public record ItemDiagnostico(UUID referenciaUuid, TipoItemDiagnostico tipo, int quantidade) {

    /**
     * Valida os campos do item.
     *
     * @throws AppException quando algum campo é inválido ({@code 400})
     */
    public ItemDiagnostico {
        if (referenciaUuid == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("referenciaUuid"));
        }
        if (tipo == null) {
            throw AppException.requisicaoInvalida(Messages.campoObrigatorio("tipo"));
        }
        if (quantidade < 1) {
            throw AppException.requisicaoInvalida("A quantidade do item deve ser maior que zero");
        }
    }
}
