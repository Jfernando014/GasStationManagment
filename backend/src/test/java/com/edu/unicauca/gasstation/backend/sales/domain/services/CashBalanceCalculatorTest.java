package com.edu.unicauca.gasstation.backend.sales.domain.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.edu.unicauca.gasstation.backend.sales.domain.models.CashDifferenceStatus;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CashBalanceCalculatorTest {

    private static BigDecimal cop(String value) {
        return new BigDecimal(value);
    }

    @Test
    void thePlanillaBalanceIsTheCashMovementsBalancePlusTheAccumulatedStationCash() {
        BigDecimal planilla = CashBalanceCalculator.planillaBalance(cop("12114000"), cop("12516000"));

        assertThat(planilla).isEqualByComparingTo("24630000");
    }

    @ParameterizedTest(name = "Dominus {0} contra planilla {1}: {3}")
    @CsvSource({
            // 01/08: the planilla has more cash than Dominus
            "24629469,  24630000, -531, PLANILLA_MAYOR",
            "24630500,  24630000,  500, PLANILLA_MENOR",
            "500000.00, 500000,      0, CUADRA"})
    void theDifferenceIsDominusLessThePlanillaAndItsSignGivesTheStatus(
            BigDecimal dominus, BigDecimal planilla, String expected, CashDifferenceStatus status) {
        BigDecimal difference = CashBalanceCalculator.difference(dominus, planilla);

        assertThat(difference).isEqualByComparingTo(expected);
        assertThat(CashBalanceCalculator.statusOf(difference)).isEqualTo(status);
    }

    @Test
    void resultsKeepTwoDecimalsAndRoundHalfUp() {
        assertThat(CashBalanceCalculator.difference(cop("100"), cop("100.005")).toPlainString()).isEqualTo("-0.01");
        assertThat(CashBalanceCalculator.difference(cop("100.005"), cop("100")).toPlainString()).isEqualTo("0.01");
        assertThat(CashBalanceCalculator.planillaBalance(cop("1"), cop("2")).scale()).isEqualTo(2);
    }

    @Test
    void doesNotAcceptMissingFigures() {
        assertThatThrownBy(() -> CashBalanceCalculator.planillaBalance(null, BigDecimal.ONE))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> CashBalanceCalculator.planillaBalance(BigDecimal.ONE, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> CashBalanceCalculator.difference(null, BigDecimal.ONE))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> CashBalanceCalculator.difference(BigDecimal.ONE, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> CashBalanceCalculator.statusOf(null)).isInstanceOf(NullPointerException.class);
    }
}
