package com.edu.unicauca.gasstation.backend.inventory.domain.services;

import com.edu.unicauca.gasstation.backend.inventory.domain.models.GaugePoint;
import com.edu.unicauca.gasstation.backend.inventory.domain.models.GaugeTable;
import com.edu.unicauca.gasstation.backend.inventory.exception.HeightExceedsGaugeException;
import com.edu.unicauca.gasstation.backend.inventory.exception.InvalidGaugeTableException;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.math.BigDecimal;
import java.util.stream.Stream;

import static com.edu.unicauca.gasstation.backend.inventory.GaugeTestData.assertInvalidGauge;
import static com.edu.unicauca.gasstation.backend.inventory.GaugeTestData.curve;
import static com.edu.unicauca.gasstation.backend.inventory.GaugeTestData.point;
import static com.edu.unicauca.gasstation.backend.inventory.GaugeTestData.table;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GaugeTableTest {

    // ---------- validate ----------

    @ParameterizedTest
    @MethodSource("validTables")
    void validateAcceptsAValidTable(GaugeTable table) {
        assertThatCode(table::validate).doesNotThrowAnyException();
    }

    static Stream<Named<GaugeTable>> validTables() {
        return Stream.of(
                Named.of("curva real", curve(null, "Curva")),
                Named.of("mismo volumen con mayor altura", table(null, "Curva", point("0", "1"), point("1", "1"))),
                Named.of("un decimal en la altura", table(null, "Curva", point("55.5", "1"), point("56", "3"))),
                Named.of("ceros finales y la altura máxima",
                        table(null, "Curva", point("100.0", "1.00"), point("9999.9", "3"))));
    }

    @ParameterizedTest
    @MethodSource("invalidTables")
    void validateRejectsAnInvalidTable(GaugeTable table, String field) {
        assertInvalidGauge(table::validate, field);
    }

    static Stream<Arguments> invalidTables() {
        return Stream.of(
                invalid("un solo punto", "points", point("1", "1")),
                invalid("sin puntos", "points"),
                invalid("altura repetida", "points[1]", point("1", "1"), point("1", "2")),
                invalid("altura menor que la anterior", "points[2]", point("1", "1"), point("5", "5"), point("3", "6")),
                invalid("volumen menor que el anterior", "points[1]", point("1", "10"), point("2", "9")),
                invalid("altura negativa", "points[0]", point("-1", "1"), point("2", "3")),
                invalid("volumen negativo", "points[0]", point("1", "-1"), point("2", "3")),
                invalid("sin altura", "points[0]", new GaugePoint(null, new BigDecimal("1")), point("2", "3")),
                invalid("dos decimales en la altura", "points[0]", point("10.25", "1"), point("11", "3")),
                invalid("tres decimales en el volumen", "points[1]", point("1", "1"), point("2", "1.005")),
                invalid("cinco enteros en la altura", "points[1]", point("1", "1"), point("10000", "3")));
    }

    private static Arguments invalid(String reason, String field, GaugePoint... points) {
        return Arguments.of(Named.of(reason, table(null, "Curva", points)), field);
    }

    @Test
    void invalidGaugeTableExceptionUsesTheDetailAsMessage() {
        GaugeTable table = table(null, "Curva", point("1", "1"), point("1", "2"));

        assertThatThrownBy(table::validate)
                .isInstanceOfSatisfying(InvalidGaugeTableException.class, e -> {
                    assertThat(e.getDetail()).isNotBlank();
                    assertThat(e.getMessage()).isEqualTo(e.getDetail());
                });
    }

    @Test
    void invalidGaugeTableExceptionFallsBackToTheGenericMessageWithoutDetail() {
        assertThat(new InvalidGaugeTableException("points", null).getMessage())
                .isEqualTo("Please correct the height and volume values");
        assertThat(new InvalidGaugeTableException("points", "  ").getMessage())
                .isEqualTo("Please correct the height and volume values");
    }

    // ---------- volumeAt ----------

    @ParameterizedTest(name = "{0} a {1} cm: {2} gal")
    @MethodSource("volumes")
    void volumeAtInterpolatesTheCertifiedCurve(GaugeTable table, String heightCm, String gallons) {
        assertThat(table.volumeAt(new BigDecimal(heightCm))).isEqualByComparingTo(gallons);
    }

    static Stream<Arguments> volumes() {
        Named<GaugeTable> curve = Named.of("curva real", curve(null, "Curva"));
        Named<GaugeTable> thirds = Named.of("tercios", table(null, "Curva", point("0", "0"), point("3", "10")));
        return Stream.of(
                // por debajo del primer punto no hay galones
                Arguments.of(curve, "0", "0"),
                Arguments.of(curve, "0.5", "0"),
                // primer punto, punto intermedio exacto y último punto
                Arguments.of(curve, "1", "1"),
                Arguments.of(curve, "55", "559"),
                Arguments.of(curve, "238", "3090"),
                // 1 cm -> 1 gal y 5 cm -> 16 gal: a 3 cm, 8,5
                Arguments.of(curve, "3", "8.5"),
                // 55 cm -> 559 gal y 56 cm -> 574 gal: a mitad de camino, 566,5
                Arguments.of(curve, "55.5", "566.5"),
                // el resultado se redondea a dos decimales
                Arguments.of(thirds, "1", "3.33"));
    }

    @Test
    void volumeAboveTheLastPointThrowsWithTheMaximumHeight() {
        assertThatThrownBy(() -> curve(null, "Curva").volumeAt(new BigDecimal("238.1")))
                .isInstanceOfSatisfying(HeightExceedsGaugeException.class,
                        e -> assertThat(e.getMaxHeightCm()).isEqualByComparingTo("238"));
    }

    @Test
    void volumeAtRejectsANegativeHeight() {
        assertThatThrownBy(() -> curve(null, "Curva").volumeAt(new BigDecimal("-1")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void volumeAtRejectsANullHeight() {
        assertThatThrownBy(() -> curve(null, "Curva").volumeAt(null)).isInstanceOf(NullPointerException.class);
    }

    // ---------- derived values ----------

    @Test
    void exposesTheLimitsOfTheCurve() {
        GaugeTable table = curve(null, "Curva");

        assertThat(table.minHeightCm()).isEqualByComparingTo("1");
        assertThat(table.maxHeightCm()).isEqualByComparingTo("238");
        assertThat(table.maxVolumeGallons()).isEqualByComparingTo("3090");
    }
}
