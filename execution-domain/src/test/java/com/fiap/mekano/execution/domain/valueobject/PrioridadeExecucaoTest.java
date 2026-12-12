package com.fiap.mekano.execution.domain.valueobject;

import com.fiap.mekano.execution.domain.exception.AppException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PrioridadeExecucaoTest {

    @Test
    void deveCriarPrioridadeNoLimiteInferior() {
        assertThat(PrioridadeExecucao.de(0).getValor()).isZero();
    }

    @Test
    void deveCriarPrioridadeNoLimiteSuperior() {
        assertThat(PrioridadeExecucao.de(9).getValor()).isEqualTo(9);
    }

    @Test
    void deveRejeitarValorNegativo() {
        assertThatThrownBy(() -> PrioridadeExecucao.de(-1))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(400);
    }

    @Test
    void deveRejeitarValorAcimaDoMaximo() {
        assertThatThrownBy(() -> PrioridadeExecucao.de(10))
                .isInstanceOf(AppException.class)
                .extracting("status").isEqualTo(400);
    }

    @Test
    void deveCompararUrgencia() {
        assertThat(PrioridadeExecucao.de(1).maisUrgenteQue(PrioridadeExecucao.de(5))).isTrue();
        assertThat(PrioridadeExecucao.de(5).maisUrgenteQue(PrioridadeExecucao.de(1))).isFalse();
    }

    @Test
    void deveUsarPadraoCinco() {
        assertThat(PrioridadeExecucao.padrao().getValor()).isEqualTo(5);
    }
}
