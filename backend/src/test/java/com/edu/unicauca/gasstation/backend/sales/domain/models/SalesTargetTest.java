package com.edu.unicauca.gasstation.backend.sales.domain.models;

import java.math.BigDecimal;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SalesTargetTest {

    @ParameterizedTest
    @ValueSource(strings = {"-1", "-0.0000000001", "-8400000"})
    void rejectsNegativeValuesForBothCategories(String value) {
        assertThatThrownBy(() -> new SalesTarget(
                identity(SalesTargetPeriod.annual(2026), SalesTargetCategory.FUEL_AGGREGATE),
                new BigDecimal(value), SalesTargetUnit.GALLONS))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("value must not be negative");
        assertThatThrownBy(() -> new SalesTarget(
                identity(SalesTargetPeriod.annual(2026), SalesTargetCategory.BASKET),
                new BigDecimal(value), SalesTargetUnit.COP))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("value must not be negative");
    }

    @Test
    void acceptsZeroWithoutIntroducingAPositiveOnlyRule() {
        for (SalesTargetCategory category : SalesTargetCategory.values()) {
            SalesTargetUnit unit = category == SalesTargetCategory.FUEL_AGGREGATE
                    ? SalesTargetUnit.GALLONS : SalesTargetUnit.COP;
            SalesTarget target = new SalesTarget(
                    identity(SalesTargetPeriod.annual(2026), category), new BigDecimal("0.000"), unit);
            assertThat(target.value()).isEqualTo(new BigDecimal("0.000"));
        }
    }

    @ParameterizedTest(name = "sin {3}")
    @MethodSource("incompleteTargets")
    void rejectsAMissingComponent(SalesTargetIdentity identity, BigDecimal value, SalesTargetUnit unit,
                                  String component) {
        assertThatThrownBy(() -> new SalesTarget(identity, value, unit))
                .isInstanceOf(NullPointerException.class).hasMessage(component);
    }

    static Stream<Arguments> incompleteTargets() {
        var fuel = identity(SalesTargetPeriod.annual(2026), SalesTargetCategory.FUEL_AGGREGATE);
        return Stream.of(
                Arguments.of(null, BigDecimal.ONE, SalesTargetUnit.GALLONS, "identity"),
                Arguments.of(fuel, null, SalesTargetUnit.GALLONS, "value"),
                Arguments.of(fuel, BigDecimal.ONE, null, "unit"));
    }

    @ParameterizedTest
    @CsvSource({"FUEL_AGGREGATE, COP", "BASKET, GALLONS"})
    void rejectsAUnitThatDoesNotBelongToTheCategory(SalesTargetCategory category, SalesTargetUnit unit) {
        assertThatThrownBy(() -> new SalesTarget(
                identity(SalesTargetPeriod.annual(2026), category), BigDecimal.ONE, unit))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"26920.123456789012345678900", "8400000.000", "0.000000000000000000001"})
    void preservesDecimalPrecisionAndScaleForBothUnits(String value) {
        BigDecimal amount = new BigDecimal(value);
        SalesTarget fuel = new SalesTarget(
                identity(SalesTargetPeriod.monthly(2026, 8), SalesTargetCategory.FUEL_AGGREGATE),
                amount, SalesTargetUnit.GALLONS);
        SalesTarget basket = new SalesTarget(
                identity(SalesTargetPeriod.monthly(2026, 8), SalesTargetCategory.BASKET),
                amount, SalesTargetUnit.COP);

        assertThat(fuel.value()).isEqualTo(amount);
        assertThat(basket.value()).isEqualTo(amount);
        assertThat(fuel.value().scale()).isEqualTo(amount.scale());
        assertThat(basket.value().scale()).isEqualTo(amount.scale());
    }

    private static SalesTargetIdentity identity(SalesTargetPeriod period, SalesTargetCategory category) {
        return new SalesTargetIdentity(period, category);
    }
}
