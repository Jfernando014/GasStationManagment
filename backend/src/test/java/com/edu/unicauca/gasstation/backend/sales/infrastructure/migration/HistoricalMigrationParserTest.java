package com.edu.unicauca.gasstation.backend.sales.infrastructure.migration;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class HistoricalMigrationParserTest {

    private final HistoricalMigrationParser parser = new HistoricalMigrationParser();

    @Test
    void parsesAValidCsvAndAppliesTheDefaultTotals() {
        String csv = HistoricalMigrationTemplate.HEADER + "\n"
                + validRow("2026-09-01", "317", "1234567890", "DIA", "300000.00", "200000.00") + "\n";

        HistoricalMigrationParser.ParseResult result = parseCsv(csv);

        assertThat(result.atrErrors()).isEmpty();
        assertThat(result.atrTotalRows()).isEqualTo(1);
        assertThat(result.atrRows()).hasSize(1);
        var row = result.atrRows().getFirst();
        assertThat(row.atrDate()).isEqualTo(LocalDate.of(2026, 9, 1));
        assertThat(row.atrConsecutive()).isEqualTo(317);
        assertThat(row.atrCash()).isEqualByComparingTo("1000.00");
        assertThat(row.atrGallonsMotor()).isEqualByComparingTo("100.000");
        assertThat(row.atrTotalDelivered()).isEqualByComparingTo("1600.00");
        assertThat(row.atrRealDiscrepancy()).isEqualByComparingTo("50.00");
        assertThat(row.atrResultStatus()).isEqualTo("SOBRA");
        assertThat(row.atrMastercard()).isEqualByComparingTo("300000.00");
        assertThat(row.hasCardAmounts()).isTrue();
    }

    @Test
    void allowsTheSameConsecutiveForSeveralVendorsOfTheSameDate() {
        String csv = HistoricalMigrationTemplate.HEADER + "\n"
                + validRow("2026-09-01", "317", "1234567890", "DIA", "0.00", "0.00") + "\n"
                + validRow("2026-09-01", "317", "0987654321", "NOCHE", "0.00", "0.00") + "\n";

        HistoricalMigrationParser.ParseResult result = parseCsv(csv);

        assertThat(result.atrErrors()).isEmpty();
        assertThat(result.atrRows()).hasSize(2);
    }

    @Test
    void generatedTemplateContainsOnlySourceColumnsAndDedicatedSheets() throws Exception {
        try (XSSFWorkbook objWorkbook = new XSSFWorkbook(new ByteArrayInputStream(HistoricalMigrationTemplate.xlsx()))) {
            Sheet objData = objWorkbook.getSheet("Datos");
            Sheet objExample = objWorkbook.getSheet("Ejemplo");
            Sheet objInstructions = objWorkbook.getSheet("Instrucciones");

            assertThat(objData).isNotNull();
            assertThat(objData.getRow(0).getPhysicalNumberOfCells()).isEqualTo(21);
            assertThat(objData.getLastRowNum()).isZero();
            assertThat(objData.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Fecha");
            assertThat(objData.getRow(0).getCell(20).getStringCellValue()).isEqualTo("Puntos Colombia");
            assertThat(objExample).isNotNull();
            assertThat(objExample.getLastRowNum()).isEqualTo(2);
            assertThat(objInstructions).isNotNull();
            assertThat(objInstructions.getRow(0).getCell(0).getStringCellValue()).contains("migración histórica");
        }
    }

    @Test
    void acceptsSemicolonSeparatorAndDayFirstDates() {
        String header = HistoricalMigrationTemplate.HEADER.replace(",", ";");
        String line = validRow("01/09/2026", "317", "1234567890", "DIA", "0.00", "0.00").replace(",", ";");

        HistoricalMigrationParser.ParseResult result = parseCsv(header + "\n" + line + "\n");

        assertThat(result.atrErrors()).isEmpty();
        assertThat(result.atrRows().getFirst().atrDate()).isEqualTo(LocalDate.of(2026, 9, 1));
    }

    @Test
    void reportsFormatErrorsWithTheirLineNumberAndKeepsReadingTheRest() {
        String csv = HistoricalMigrationTemplate.HEADER + "\n"
                + validRow("2026-09-01", "317", "1234567890", "DIA", "0.00", "0.00") + "\n"
                + validRow("2026-13-40", "318", "1234567890", "DIA", "0.00", "0.00") + "\n"
                + validRow("2026-09-02", "319", "", "DIA", "0.00", "0.00") + "\n";

        HistoricalMigrationParser.ParseResult result = parseCsv(csv);

        assertThat(result.atrTotalRows()).isEqualTo(3);
        assertThat(result.atrRows()).hasSize(1);
        assertThat(result.atrErrors()).hasSize(2);
        assertThat(result.atrErrors().get(0).atrLineNumber()).isEqualTo(3);
        assertThat(result.atrErrors().get(0).atrField()).isEqualTo("fecha");
        assertThat(result.atrErrors().get(1).atrLineNumber()).isEqualTo(4);
        assertThat(result.atrErrors().get(1).atrField()).isEqualTo("documento_vendedor");
    }

    @Test
    void rejectsDuplicatedNaturalKeyAndDuplicatedConsecutive() {
        String duplicatedKey = HistoricalMigrationTemplate.HEADER + "\n"
                + validRow("2026-09-01", "317", "1234567890", "DIA", "0.00", "0.00") + "\n"
                + validRow("2026-09-01", "317", "1234567890", "DIA", "0.00", "0.00") + "\n";

        HistoricalMigrationParser.ParseResult keyResult = parseCsv(duplicatedKey);
        assertThat(keyResult.atrRows()).hasSize(1);
        assertThat(keyResult.atrErrors()).singleElement()
                .satisfies(error -> {
                    assertThat(error.atrLineNumber()).isEqualTo(3);
                    assertThat(error.atrField()).isEqualTo("turno");
                });

        String duplicatedConsecutive = HistoricalMigrationTemplate.HEADER + "\n"
                + validRow("2026-09-01", "317", "1234567890", "DIA", "0.00", "0.00") + "\n"
                + validRow("2026-09-02", "317", "1234567890", "DIA", "0.00", "0.00") + "\n";

        HistoricalMigrationParser.ParseResult consecutiveResult = parseCsv(duplicatedConsecutive);
        assertThat(consecutiveResult.atrErrors()).singleElement()
                .satisfies(error -> assertThat(error.atrField()).isEqualTo("consecutivo"));
    }

    @Test
    void rejectsTwoCardRecordsForTheSameVendorAndDay() {
        String csv = HistoricalMigrationTemplate.HEADER + "\n"
                + validRow("2026-09-01", "317", "1234567890", "DIA", "300000.00", "200000.00") + "\n"
                + validRow("2026-09-01", "317", "1234567890", "NOCHE", "100000.00", "0.00") + "\n";

        HistoricalMigrationParser.ParseResult result = parseCsv(csv);

        assertThat(result.atrRows()).hasSize(1);
        assertThat(result.atrErrors()).singleElement()
                .satisfies(error -> {
                    assertThat(error.atrLineNumber()).isEqualTo(3);
                    assertThat(error.atrField()).isEqualTo("mastercard");
                });
    }

    @Test
    void rejectsAMissingRequiredHeader() {
        HistoricalMigrationParser.ParseResult result = parseCsv("fecha,consecutivo\n2026-09-01,317\n");

        assertThat(result.atrTotalRows()).isZero();
        assertThat(result.atrErrors()).singleElement()
                .satisfies(error -> {
                    assertThat(error.atrLineNumber()).isEqualTo(1);
                    assertThat(error.atrField()).isEqualTo("encabezado");
                });
    }

    @Test
    void parsesAnXlsxWorkbook() throws Exception {
        String csvLine = validRow("2026-09-01", "317", "1234567890", "DIA", "300000.00", "200000.00");
        byte[] workbook;
        try (XSSFWorkbook objWorkbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = objWorkbook.createSheet("Migracion");
            Row header = sheet.createRow(0);
            String[] headers = HistoricalMigrationTemplate.HEADER.split(",");
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }
            Row data = sheet.createRow(1);
            String[] values = csvLine.split(",", -1);
            for (int i = 0; i < values.length; i++) {
                data.createCell(i).setCellValue(values[i]);
            }
            objWorkbook.write(output);
            workbook = output.toByteArray();
        }

        HistoricalMigrationParser.ParseResult result = parser.parse("historico.xlsx", workbook);

        assertThat(result.atrErrors()).isEmpty();
        assertThat(result.atrRows()).hasSize(1);
        assertThat(result.atrRows().getFirst().atrConsecutive()).isEqualTo(317);
    }

    private HistoricalMigrationParser.ParseResult parseCsv(String prmCsv) {
        return parser.parse("historico.csv", prmCsv.getBytes(StandardCharsets.UTF_8));
    }

    private static String validRow(String prmDate, String prmConsecutive, String prmDocument, String prmShift,
                                   String prmMastercard, String prmVisa) {
        return String.join(",",
                prmDate, prmConsecutive, prmDocument, "Vendedor de Prueba", prmShift, "1",
                "1000.00", "0.00", "500.00", "100.00", "0.00",
                "100.000", "10.000", "5.000", "0.000",
                "50.00", "1550.00",
                prmMastercard, prmVisa, "0.00", "15000.00");
    }

    @Test
    void keepsMoneyAndGallonScales() {
        HistoricalMigrationParser.ParseResult result = parseCsv(HistoricalMigrationTemplate.HEADER + "\n"
                + validRow("2026-09-01", "317", "1234567890", "DIA", "0.00", "0.00") + "\n");

        assertThat(result.atrRows().getFirst().atrCash().scale()).isEqualTo(2);
        assertThat(result.atrRows().getFirst().atrGallonsMotor()).isEqualTo(new BigDecimal("100.000"));
    }
}
