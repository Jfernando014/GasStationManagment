package com.edu.unicauca.gasstation.backend.inventory.domain.services;

import com.edu.unicauca.gasstation.backend.inventory.domain.models.GaugePoint;
import com.edu.unicauca.gasstation.backend.inventory.domain.models.GaugeTable;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Stream;

import static com.edu.unicauca.gasstation.backend.inventory.GaugeTestData.assertInvalidGauge;
import static com.edu.unicauca.gasstation.backend.inventory.GaugeTestData.curve;
import static com.edu.unicauca.gasstation.backend.inventory.GaugeTestData.point;
import static com.edu.unicauca.gasstation.backend.inventory.GaugeTestData.table;
import static org.assertj.core.api.Assertions.assertThat;

class GaugeCsvParserTest {

    private final GaugeCsvParser parser = new GaugeCsvParser();

    // ---------- parse: formato ----------

    @ParameterizedTest
    @MethodSource("acceptedFiles")
    void parsesTheAcceptedFormats(String content, List<GaugePoint> expected) {
        assertThat(parser.parse(content))
                .usingRecursiveComparison()
                .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
                .isEqualTo(expected);
    }

    static Stream<Arguments> acceptedFiles() {
        List<GaugePoint> integers = List.of(point("1", "1"), point("2", "4"));
        List<GaugePoint> decimals = List.of(point("10.5", "100.25"), point("11", "110"));
        return Stream.of(
                file("comas con cabecera", "Altura_cm,Volumen_Galones\n1,1\n2,4\n", integers),
                file("finales de línea de Windows", "Altura_cm,Volumen_Galones\r\n1,1\r\n2,4\r\n", integers),
                file("marca de orden de bytes de Excel", "﻿Altura_cm,Volumen_Galones\n1,1\n2,4", integers),
                file("punto y coma con coma decimal", "10,5;100,25\n11;110", decimals),
                file("tabulador con coma decimal y cabecera", "Altura\tVolumen\n10,5\t100,25\n",
                        List.of(point("10.5", "100.25"))),
                file("comas con punto decimal y sin cabecera", "10.5,100.25\n11,110", decimals));
    }

    private static Arguments file(String format, String content, List<GaugePoint> expected) {
        return Arguments.of(Named.of(format, content), expected);
    }

    @Test
    void returnsNoPointsForNullEmptyOrHeaderOnlyContent() {
        assertThat(parser.parse(null)).isEmpty();
        assertThat(parser.parse("")).isEmpty();
        assertThat(parser.parse("Altura_cm,Volumen_Galones\n")).isEmpty();
    }

    // ---------- parse: errores ----------

    @ParameterizedTest
    @MethodSource("rejectedFiles")
    void rejectsAnInvalidLineAndPointsToIt(String content, String field) {
        assertInvalidGauge(() -> parser.parse(content), field);
    }

    static Stream<Arguments> rejectedFiles() {
        return Stream.of(
                // "10,5,100" son tres columnas: no se adivina qué coma es decimal
                Arguments.of(Named.of("coma decimal con separador coma", "10,5,100"), "line[1]"),
                Arguments.of(Named.of("valor no numérico", "1,1\n2,xyz"), "line[2]"),
                Arguments.of(Named.of("un solo valor", "1,1\n2"), "line[2]"),
                Arguments.of(Named.of("línea en blanco intermedia", "1,1\n\nabc,4"), "line[3]"));
    }

    @Test
    void doesNotReorderTheRowsSoAnUnorderedFileIsRejectedByTheTable() {
        List<GaugePoint> points = parser.parse("5,16\n1,1");

        assertThat(points.get(0).getHeightCm()).isEqualByComparingTo("5");
        GaugeTable table = new GaugeTable();
        table.setPoints(points);
        assertInvalidGauge(table::validate, "points[1]");
    }

    // ---------- export ----------

    @Test
    void exportWritesTheHeaderAndTheRowsWithoutTrailingZeros() {
        GaugeTable table = table(1L, "Curva", point("1.0", "1.00"), point("55.5", "566.50"), point("100.0", "1000.00"));

        assertThat(parser.export(table))
                .isEqualTo("Altura_cm,Volumen_Galones\n1,1\n55.5,566.5\n100,1000\n");
    }

    @Test
    void exportedFileCanBeImportedAgainUnchanged() {
        GaugeTable original = curve(1L, "Curva");

        List<GaugePoint> imported = parser.parse(parser.export(original));

        assertThat(imported).hasSameSizeAs(original.getPoints());
        for (int i = 0; i < imported.size(); i++) {
            assertThat(imported.get(i).getHeightCm()).isEqualByComparingTo(original.getPoints().get(i).getHeightCm());
            assertThat(imported.get(i).getVolumeGallons())
                    .isEqualByComparingTo(original.getPoints().get(i).getVolumeGallons());
        }
    }
}
