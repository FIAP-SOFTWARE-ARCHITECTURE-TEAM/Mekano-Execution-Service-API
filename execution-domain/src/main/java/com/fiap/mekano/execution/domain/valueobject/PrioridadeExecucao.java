package com.fiap.mekano.execution.domain.valueobject;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.exception.Messages;
import lombok.EqualsAndHashCode;
import lombok.Getter;

/**
 * Prioridade da execução na fila.
 *
 * <p>Faixa de {@code 0} (mais urgente) a {@code 9} (menos urgente), com padrão {@code 5}.
 * Valor imutável e validado na criação.</p>
 */
@Getter
@EqualsAndHashCode
public final class PrioridadeExecucao {

    /** Menor prioridade numérica (mais urgente). */
    public static final int MINIMA = 0;

    /** Maior prioridade numérica (menos urgente). */
    public static final int MAXIMA = 9;

    /** Valor padrão aplicado quando nenhuma prioridade é informada. */
    public static final int PADRAO = 5;

    private final int valor;

    private PrioridadeExecucao(int valor) {
        this.valor = valor;
    }

    /**
     * Cria a prioridade validando a faixa permitida.
     *
     * @param valor valor entre {@value #MINIMA} e {@value #MAXIMA}
     * @return prioridade validada
     * @throws AppException com status {@code 400} quando o valor está fora da faixa
     */
    public static PrioridadeExecucao de(int valor) {
        if (valor < MINIMA || valor > MAXIMA) {
            throw AppException.requisicaoInvalida(Messages.prioridadeForaDaFaixa(valor));
        }
        return new PrioridadeExecucao(valor);
    }

    /**
     * Prioridade padrão ({@value #PADRAO}).
     *
     * @return prioridade padrão
     */
    public static PrioridadeExecucao padrao() {
        return new PrioridadeExecucao(PADRAO);
    }

    /**
     * Compara se esta prioridade é mais urgente que outra.
     *
     * @param outra prioridade de comparação
     * @return {@code true} quando o valor é menor
     */
    public boolean maisUrgenteQue(PrioridadeExecucao outra) {
        return outra != null && valor < outra.valor;
    }

    @Override
    public String toString() {
        return Integer.toString(valor);
    }
}
