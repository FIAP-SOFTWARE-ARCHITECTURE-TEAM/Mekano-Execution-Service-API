package com.fiap.mekano.execution.domain.valueobject;

import com.fiap.mekano.execution.domain.exception.AppException;
import com.fiap.mekano.execution.domain.exception.Messages;
import lombok.EqualsAndHashCode;
import lombok.Getter;

/**
 * Prioridade manual da execução na fila (RN-013).
 *
 * <p>Faixa de {@code 0} (menos urgente) a {@code 9} (mais urgente), com padrão {@code 5}.
 * <strong>9 é a prioridade mais alta</strong> (CR-007, PEND-012). Valor imutável e validado na
 * criação.</p>
 */
@Getter
@EqualsAndHashCode
public final class PrioridadeExecucao {

    /** Menor prioridade (menos urgente). */
    public static final int MINIMA = 0;

    /** Maior prioridade (mais urgente). */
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
     * @throws AppException com status {@code 400} quando o valor está fora da faixa (ERR-014)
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
     * @return {@code true} quando o valor é maior (9 é a mais alta)
     */
    public boolean maisUrgenteQue(PrioridadeExecucao outra) {
        return outra != null && valor > outra.valor;
    }

    /**
     * Dígito de ordenação da {@code FILA_ORDEM}: {@code 9 - prioridade} (proposto no DATA_MODEL
     * §2.5.1), de modo que a ordem crescente da chave coloque a prioridade 9 primeiro.
     *
     * @return dígito de ordenação de 0 a 9
     */
    public int ordemDaFila() {
        return MAXIMA - valor;
    }

    @Override
    public String toString() {
        return Integer.toString(valor);
    }
}
