package com.edu.unicauca.gasstation.backend.sales.infrastructure.migration;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Downloadable Excel template of the consolidated historical migration. It only asks for the source columns of the
 * August operational file; totals, discrepancy and result status are calculated by the backend.
 *
 * @author javiersolanop777
 */
public final class HistoricalMigrationTemplate {

    public static final String FILE_NAME = "plantilla-migracion-historica.xlsx";
    public static final String MEDIA_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private static final String DATA_SHEET = "Datos";
    private static final String EXAMPLE_SHEET = "Ejemplo";
    private static final String INSTRUCTIONS_SHEET = "Instrucciones";

    private enum Kind {
        TEXT, INTEGER, MONEY, GALLONS, DATE
    }

    private record Column(String key, String display, Kind kind, int width) {
    }

    private record Styles(CellStyle header, CellStyle title, CellStyle section, CellStyle wrap, CellStyle text,
                          CellStyle integer, CellStyle money, CellStyle gallons, CellStyle date) {
    }

    private static final List<Column> COLUMNS = List.of(
            new Column("fecha", "Fecha", Kind.DATE, 14),
            new Column("consecutivo", "Consecutivo", Kind.INTEGER, 13),
            new Column("documento_vendedor", "Documento vendedor", Kind.TEXT, 20),
            new Column("nombre_vendedor", "Nombre vendedor", Kind.TEXT, 26),
            new Column("turno", "Turno", Kind.TEXT, 12),
            new Column("bomba", "Bomba", Kind.INTEGER, 10),
            new Column("efectivo", "Efectivo", Kind.MONEY, 15),
            new Column("ga", "GA", Kind.MONEY, 14),
            new Column("credibanco", "Credibanco", Kind.MONEY, 15),
            new Column("qr", "QR", Kind.MONEY, 14),
            new Column("redenciones", "Redenciones", Kind.MONEY, 15),
            new Column("galones_motor", "Galones motor", Kind.GALLONS, 16),
            new Column("galones_diesel", "Galones diésel", Kind.GALLONS, 16),
            new Column("galones_extra", "Galones extra", Kind.GALLONS, 16),
            new Column("galones_maxpro", "Galones Maxpro", Kind.GALLONS, 17),
            new Column("canastilla_dominus", "Canastilla Dominus", Kind.MONEY, 19),
            new Column("dominus_tirilla", "Dominus tirilla", Kind.MONEY, 18),
            new Column("mastercard", "Mastercard", Kind.MONEY, 15),
            new Column("visa", "Visa", Kind.MONEY, 14),
            new Column("amex", "Amex", Kind.MONEY, 14),
            new Column("puntos_colombia", "Puntos Colombia", Kind.MONEY, 18));

    public static final String HEADER = COLUMNS.stream()
            .map(Column::key)
            .collect(Collectors.joining(","));

    private static final List<List<Object>> SAMPLE_ROWS = List.of(
            List.of(LocalDate.of(2026, 9, 1), 317, "1234567890", "Vendedor Ejemplo", "DIA", 1,
                    money("1000000.00"), money("0.00"), money("500000.00"), money("100000.00"), money("0.00"),
                    money("100.000"), money("10.000"), money("5.000"), money("0.000"),
                    money("50000.00"), money("1550000.00"),
                    money("300000.00"), money("200000.00"), money("0.00"), money("15000.00")),
            List.of(LocalDate.of(2026, 9, 1), 317, "0987654321", "Vendedor Dos", "NOCHE", 2,
                    money("800000.00"), money("0.00"), money("400000.00"), money("50000.00"), money("0.00"),
                    money("80.000"), money("8.000"), money("2.000"), money("0.000"),
                    money("20000.00"), money("1300000.00"),
                    money("250000.00"), money("150000.00"), money("0.00"), money("15000.00")));

    private HistoricalMigrationTemplate() {
    }

    public static byte[] xlsx() {
        try (Workbook objWorkbook = new XSSFWorkbook(); ByteArrayOutputStream objOutput = new ByteArrayOutputStream()) {
            Styles objStyles = createStyles(objWorkbook);
            writeDataSheet(objWorkbook.createSheet(DATA_SHEET), objStyles, false);
            writeDataSheet(objWorkbook.createSheet(EXAMPLE_SHEET), objStyles, true);
            writeInstructions(objWorkbook.createSheet(INSTRUCTIONS_SHEET), objStyles);
            objWorkbook.write(objOutput);
            return objOutput.toByteArray();
        } catch (IOException objException) {
            throw new UncheckedIOException("No se pudo generar la plantilla de migración histórica", objException);
        }
    }

    private static void writeDataSheet(Sheet prmSheet, Styles prmStyles, boolean prmWithSamples) {
        Row objHeader = prmSheet.createRow(0);
        objHeader.setHeightInPoints(32);
        for (int i = 0; i < COLUMNS.size(); i++) {
            Column objColumn = COLUMNS.get(i);
            Cell objCell = objHeader.createCell(i);
            objCell.setCellValue(objColumn.display());
            objCell.setCellStyle(prmStyles.header());
            prmSheet.setColumnWidth(i, objColumn.width() * 256);
            prmSheet.setDefaultColumnStyle(i, styleFor(prmStyles, objColumn.kind()));
        }
        if (prmWithSamples) {
            for (int r = 0; r < SAMPLE_ROWS.size(); r++) {
                Row objRow = prmSheet.createRow(r + 1);
                List<Object> objValues = SAMPLE_ROWS.get(r);
                for (int c = 0; c < COLUMNS.size(); c++) {
                    Cell objCell = objRow.createCell(c);
                    writeValue(objCell, COLUMNS.get(c).kind(), objValues.get(c));
                    objCell.setCellStyle(styleFor(prmStyles, COLUMNS.get(c).kind()));
                }
            }
        }
        prmSheet.createFreezePane(0, 1);
        int objLastRow = prmWithSamples ? SAMPLE_ROWS.size() : 0;
        prmSheet.setAutoFilter(new CellRangeAddress(0, objLastRow, 0, COLUMNS.size() - 1));
    }

    private static void writeInstructions(Sheet prmSheet, Styles prmStyles) {
        prmSheet.setColumnWidth(0, 38 * 256);
        prmSheet.setColumnWidth(1, 14 * 256);
        prmSheet.setColumnWidth(2, 90 * 256);

        Row objTitle = prmSheet.createRow(0);
        objTitle.setHeightInPoints(24);
        Cell objTitleCell = objTitle.createCell(0);
        objTitleCell.setCellValue("Plantilla de migración histórica de ventas");
        objTitleCell.setCellStyle(prmStyles.title());
        prmSheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 2));

        int objRowIndex = 2;
        objRowIndex = writeText(prmSheet, objRowIndex, prmStyles,
                "Una fila representa una jornada, un vendedor y un turno. Diligencie la hoja Datos; la hoja Ejemplo "
                        + "solo muestra dos filas de referencia.");
        objRowIndex = writeText(prmSheet, objRowIndex, prmStyles,
                "No agregue las columnas total_entregado, descuadre_real ni estado_resultado. El sistema calcula "
                        + "esos valores con efectivo + GA + Credibanco + QR + redenciones y con la tirilla Dominus.");
        objRowIndex = writeText(prmSheet, objRowIndex, prmStyles,
                "Las filas con la misma fecha, vendedor y turno ya registrados se omiten. Nunca se actualiza ni se "
                        + "borra un dato existente.");
        objRowIndex = writeText(prmSheet, objRowIndex, prmStyles,
                "Si una sola fila tiene un error, no se importa ninguna fila del archivo. Corrija el archivo y "
                        + "vuelva a subirlo completo.");
        objRowIndex++;
        objRowIndex = writeSection(prmSheet, objRowIndex, prmStyles, "Columnas del archivo");
        objRowIndex = writeColumnTableHeader(prmSheet, objRowIndex, prmStyles);
        for (Column objColumn : COLUMNS) {
            Row objRow = prmSheet.createRow(objRowIndex++);
            Cell objName = objRow.createCell(0);
            objName.setCellValue(objColumn.display());
            objName.setCellStyle(prmStyles.wrap());
            Cell objRequired = objRow.createCell(1);
            objRequired.setCellValue(isRequired(objColumn.key()) ? "Sí" : "No");
            objRequired.setCellStyle(prmStyles.wrap());
            Cell objRule = objRow.createCell(2);
            objRule.setCellValue(ruleFor(objColumn.key()));
            objRule.setCellStyle(prmStyles.wrap());
        }
    }

    private static int writeText(Sheet prmSheet, int prmRowIndex, Styles prmStyles, String prmText) {
        Row objRow = prmSheet.createRow(prmRowIndex);
        objRow.setHeightInPoints(22);
        Cell objCell = objRow.createCell(0);
        objCell.setCellValue(prmText);
        objCell.setCellStyle(prmStyles.wrap());
        prmSheet.addMergedRegion(new CellRangeAddress(prmRowIndex, prmRowIndex, 0, 2));
        return prmRowIndex + 1;
    }

    private static int writeSection(Sheet prmSheet, int prmRowIndex, Styles prmStyles, String prmText) {
        Row objRow = prmSheet.createRow(prmRowIndex);
        Cell objCell = objRow.createCell(0);
        objCell.setCellValue(prmText);
        objCell.setCellStyle(prmStyles.section());
        prmSheet.addMergedRegion(new CellRangeAddress(prmRowIndex, prmRowIndex, 0, 2));
        return prmRowIndex + 1;
    }

    private static int writeColumnTableHeader(Sheet prmSheet, int prmRowIndex, Styles prmStyles) {
        Row objRow = prmSheet.createRow(prmRowIndex);
        objRow.setHeightInPoints(20);
        String[] objHeaders = {"Columna", "Obligatoria", "Regla"};
        for (int i = 0; i < objHeaders.length; i++) {
            Cell objCell = objRow.createCell(i);
            objCell.setCellValue(objHeaders[i]);
            objCell.setCellStyle(prmStyles.header());
        }
        return prmRowIndex + 1;
    }

    private static boolean isRequired(String prmColumn) {
        return switch (prmColumn) {
            case "bomba", "mastercard", "visa", "amex", "puntos_colombia" -> false;
            default -> true;
        };
    }

    private static String ruleFor(String prmColumn) {
        return switch (prmColumn) {
            case "fecha" -> "Fecha de la jornada. Use una fecha de Excel o texto AAAA-MM-DD.";
            case "consecutivo" -> "Número de la jornada. Entero mayor que cero; todas las filas de una misma fecha "
                    + "deben usar el mismo consecutivo y no puede pertenecer a otra fecha.";
            case "documento_vendedor" -> "Debe existir en el catálogo de vendedores con rol TITULAR o APOYO.";
            case "nombre_vendedor" -> "Nombre del vendedor tal como aparece en la planilla.";
            case "turno" -> "Código o nombre del turno trabajado, por ejemplo DIA o NOCHE.";
            case "bomba" -> "Número de bomba. Entero mayor que cero.";
            case "efectivo" -> "Monto en pesos. Mayor o igual a cero, máximo 2 decimales.";
            case "ga" -> "Gastos administrativos en pesos. Mayor o igual a cero, máximo 2 decimales.";
            case "credibanco" -> "Monto Credibanco en pesos. Mayor o igual a cero, máximo 2 decimales.";
            case "qr" -> "Monto QR en pesos. Mayor o igual a cero, máximo 2 decimales.";
            case "redenciones" -> "Monto de redenciones en pesos. Mayor o igual a cero, máximo 2 decimales.";
            case "galones_motor", "galones_diesel", "galones_extra", "galones_maxpro" ->
                    "Galones. Mayor o igual a cero, máximo 3 decimales.";
            case "canastilla_dominus", "dominus_tirilla" ->
                    "Monto Dominus en pesos. Mayor o igual a cero, máximo 2 decimales.";
            case "mastercard", "visa", "amex" ->
                    "Monto en pesos. Solo una fila por vendedor y fecha puede traer montos de tarjeta.";
            case "puntos_colombia" ->
                    "Puntos Colombia del día. Si varias filas de la misma fecha lo traen, debe ser el mismo valor.";
            default -> "";
        };
    }

    private static void writeValue(Cell prmCell, Kind prmKind, Object prmValue) {
        if (prmValue == null) {
            return;
        }
        switch (prmKind) {
            case TEXT -> prmCell.setCellValue((String) prmValue);
            case DATE -> prmCell.setCellValue(Date.valueOf((LocalDate) prmValue));
            case INTEGER, MONEY, GALLONS -> prmCell.setCellValue(((Number) prmValue).doubleValue());
        }
    }

    private static CellStyle styleFor(Styles prmStyles, Kind prmKind) {
        return switch (prmKind) {
            case TEXT -> prmStyles.text();
            case INTEGER -> prmStyles.integer();
            case MONEY -> prmStyles.money();
            case GALLONS -> prmStyles.gallons();
            case DATE -> prmStyles.date();
        };
    }

    private static Styles createStyles(Workbook prmWorkbook) {
        Font objHeaderFont = prmWorkbook.createFont();
        objHeaderFont.setBold(true);
        objHeaderFont.setColor(IndexedColors.WHITE.getIndex());
        objHeaderFont.setFontHeightInPoints((short) 11);

        CellStyle objHeader = prmWorkbook.createCellStyle();
        objHeader.setFont(objHeaderFont);
        objHeader.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        objHeader.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        objHeader.setAlignment(HorizontalAlignment.CENTER);
        objHeader.setVerticalAlignment(VerticalAlignment.CENTER);
        objHeader.setWrapText(true);
        objHeader.setBorderBottom(BorderStyle.THIN);
        objHeader.setBottomBorderColor(IndexedColors.WHITE.getIndex());

        Font objTitleFont = prmWorkbook.createFont();
        objTitleFont.setBold(true);
        objTitleFont.setFontHeightInPoints((short) 14);
        objTitleFont.setColor(IndexedColors.DARK_BLUE.getIndex());
        CellStyle objTitle = prmWorkbook.createCellStyle();
        objTitle.setFont(objTitleFont);
        objTitle.setVerticalAlignment(VerticalAlignment.CENTER);

        Font objSectionFont = prmWorkbook.createFont();
        objSectionFont.setBold(true);
        objSectionFont.setFontHeightInPoints((short) 12);
        CellStyle objSection = prmWorkbook.createCellStyle();
        objSection.setFont(objSectionFont);
        objSection.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        objSection.setFillPattern(FillPatternType.SOLID_FOREGROUND);

        CellStyle objWrap = prmWorkbook.createCellStyle();
        objWrap.setWrapText(true);
        objWrap.setVerticalAlignment(VerticalAlignment.TOP);

        CellStyle objText = baseStyle(prmWorkbook, "@");
        CellStyle objInteger = baseStyle(prmWorkbook, "0");
        CellStyle objMoney = baseStyle(prmWorkbook, "#,##0.00");
        CellStyle objGallons = baseStyle(prmWorkbook, "#,##0.000");
        CellStyle objDate = baseStyle(prmWorkbook, "yyyy-mm-dd");

        return new Styles(objHeader, objTitle, objSection, objWrap, objText, objInteger, objMoney, objGallons, objDate);
    }

    private static CellStyle baseStyle(Workbook prmWorkbook, String prmFormat) {
        CellStyle objStyle = prmWorkbook.createCellStyle();
        objStyle.setDataFormat(prmWorkbook.createDataFormat().getFormat(prmFormat));
        objStyle.setVerticalAlignment(VerticalAlignment.CENTER);
        return objStyle;
    }

    private static BigDecimal money(String prmValue) {
        return new BigDecimal(prmValue);
    }
}
