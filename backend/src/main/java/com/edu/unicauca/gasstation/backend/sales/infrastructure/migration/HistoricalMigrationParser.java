package com.edu.unicauca.gasstation.backend.sales.infrastructure.migration;

import com.edu.unicauca.gasstation.backend.sales.domain.models.HistoricalMigrationError;
import com.edu.unicauca.gasstation.backend.sales.domain.models.HistoricalMigrationRow;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Component;

/**
 * Reads the consolidated historical migration file (CSV or XLSX). It only validates the file format; catalog and
 * idempotency checks belong to the service. Rows with a format problem are reported with their line number.
 *
 * @author javiersolanop777
 */
@Component
public class HistoricalMigrationParser {

    public static final String FECHA = "fecha";
    public static final String CONSECUTIVO = "consecutivo";
    public static final String DOCUMENTO_VENDEDOR = "documento_vendedor";
    public static final String NOMBRE_VENDEDOR = "nombre_vendedor";
    public static final String TURNO = "turno";
    public static final String BOMBA = "bomba";
    public static final String EFECTIVO = "efectivo";
    public static final String GA = "ga";
    public static final String CREDIBANCO = "credibanco";
    public static final String QR = "qr";
    public static final String REDENCIONES = "redenciones";
    public static final String GALONES_MOTOR = "galones_motor";
    public static final String GALONES_DIESEL = "galones_diesel";
    public static final String GALONES_EXTRA = "galones_extra";
    public static final String GALONES_MAXPRO = "galones_maxpro";
    public static final String CANASTILLA_DOMINUS = "canastilla_dominus";
    public static final String DOMINUS_TIRILLA = "dominus_tirilla";
    public static final String TOTAL_ENTREGADO = "total_entregado";
    public static final String DESCUADRE_REAL = "descuadre_real";
    public static final String ESTADO_RESULTADO = "estado_resultado";
    public static final String MASTERCARD = "mastercard";
    public static final String VISA = "visa";
    public static final String AMEX = "amex";
    public static final String PUNTOS_COLOMBIA = "puntos_colombia";

    private static final List<String> REQUIRED_COLUMNS = List.of(
            FECHA, CONSECUTIVO, DOCUMENTO_VENDEDOR, NOMBRE_VENDEDOR, TURNO, EFECTIVO, GA, CREDIBANCO, QR,
            REDENCIONES, GALONES_MOTOR, GALONES_DIESEL, GALONES_EXTRA, GALONES_MAXPRO, CANASTILLA_DOMINUS,
            DOMINUS_TIRILLA);

    private static final Set<String> RESULT_STATUSES = Set.of("CUADRA", "SOBRA", "FALTA");

    private static final Map<String, String> HEADER_ALIASES = buildAliases();

    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ofPattern("uuuu-M-d").withResolverStyle(java.time.format.ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(java.time.format.ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("d-M-uuuu").withResolverStyle(java.time.format.ResolverStyle.STRICT));

    public ParseResult parse(String prmFileName, byte[] prmContent) {
        if (prmContent == null || prmContent.length == 0) {
            return ParseResult.error(1, "archivo", "El archivo está vacío");
        }
        String objName = prmFileName == null ? "" : prmFileName.toLowerCase(Locale.ROOT);
        if (objName.endsWith(".xlsx")) {
            return parseXlsx(prmContent);
        }
        return parseCsv(prmContent);
    }

    public record ParseResult(List<HistoricalMigrationRow> atrRows,
                              List<HistoricalMigrationError> atrErrors,
                              int atrTotalRows) {
        static ParseResult error(int prmLine, String prmField, String prmMessage) {
            return new ParseResult(List.of(), List.of(new HistoricalMigrationError(prmLine, prmField, prmMessage)), 0);
        }
    }

    private ParseResult parseCsv(byte[] prmContent) {
        String objText = new String(prmContent, StandardCharsets.UTF_8);
        if (objText.startsWith("\uFEFF")) {
            objText = objText.substring(1);
        }
        String[] objLines = objText.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        int objHeaderIndex = firstNonBlankLine(objLines);
        if (objHeaderIndex < 0) {
            return ParseResult.error(1, "archivo", "El archivo no contiene el encabezado");
        }
        char objSeparator = detectSeparator(objLines[objHeaderIndex]);
        Map<String, Integer> objIndexByColumn = mapHeaders(splitLine(objLines[objHeaderIndex], objSeparator));
        List<String> objMissing = missingColumns(objIndexByColumn);
        if (!objMissing.isEmpty()) {
            return missingHeaderError(objMissing);
        }
        RowCollector objCollector = new RowCollector();
        for (int i = objHeaderIndex + 1; i < objLines.length; i++) {
            List<String> objCells = splitLine(objLines[i], objSeparator);
            if (isBlank(objCells)) {
                continue;
            }
            objCollector.totalRows++;
            objCollector.process(i + 1, objIndexByColumn, objCells);
        }
        return objCollector.result();
    }

    private ParseResult parseXlsx(byte[] prmContent) {
        try (Workbook objWorkbook = WorkbookFactory.create(new ByteArrayInputStream(prmContent))) {
            if (objWorkbook.getNumberOfSheets() == 0) {
                return ParseResult.error(1, "archivo", "El archivo no contiene hojas");
            }
            Sheet objSheet = objWorkbook.getSheetAt(0);
            int objHeaderIndex = firstNonBlankRow(objSheet);
            if (objHeaderIndex < 0) {
                return ParseResult.error(1, "archivo", "El archivo no contiene el encabezado");
            }
            Map<String, Integer> objIndexByColumn = mapHeaders(readRow(objSheet.getRow(objHeaderIndex)));
            List<String> objMissing = missingColumns(objIndexByColumn);
            if (!objMissing.isEmpty()) {
                return missingHeaderError(objMissing);
            }
            RowCollector objCollector = new RowCollector();
            for (int i = objHeaderIndex + 1; i <= objSheet.getLastRowNum(); i++) {
                List<String> objCells = readRow(objSheet.getRow(i));
                if (isBlank(objCells)) {
                    continue;
                }
                objCollector.totalRows++;
                objCollector.process(i + 1, objIndexByColumn, objCells);
            }
            return objCollector.result();
        } catch (IOException | RuntimeException objException) {
            return ParseResult.error(1, "archivo", "No se pudo leer el archivo. Use la plantilla CSV o XLSX");
        }
    }

    private final class RowCollector {

        private final List<HistoricalMigrationRow> objRows = new ArrayList<>();
        private final List<HistoricalMigrationError> objErrors = new ArrayList<>();
        private final Map<Long, LocalDate> objDateByConsecutive = new HashMap<>();
        private final Map<String, Integer> objLineByNaturalKey = new LinkedHashMap<>();
        private final Set<String> objVendorDaysWithCards = new HashSet<>();
        private int totalRows;

        void process(int prmLine, Map<String, Integer> prmIndexByColumn, List<String> prmCells) {
            try {
                HistoricalMigrationRow objRow = buildRow(prmLine, prmIndexByColumn, prmCells);
                String objNaturalKey = objRow.atrDate() + "|" + objRow.atrVendorDocument() + "|"
                        + normalizeShift(objRow.atrShiftName());
                Integer objDuplicatedLine = objLineByNaturalKey.get(objNaturalKey);
                if (objDuplicatedLine != null) {
                    throw new RowException(TURNO, "Ya existe otra fila para la misma fecha, vendedor y turno (línea "
                            + objDuplicatedLine + ")");
                }
                LocalDate objPreviousDate = objDateByConsecutive.get(objRow.atrConsecutive());
                if (objPreviousDate != null && !objPreviousDate.equals(objRow.atrDate())) {
                    throw new RowException(CONSECUTIVO, "El consecutivo " + objRow.atrConsecutive()
                            + " ya pertenece a la fecha " + objPreviousDate);
                }
                String objVendorDay = objRow.atrDate() + "|" + objRow.atrVendorDocument();
                if (objRow.hasCardAmounts() && objVendorDaysWithCards.contains(objVendorDay)) {
                    throw new RowException(MASTERCARD, "El vendedor ya tiene montos de tarjeta para la fecha "
                            + objRow.atrDate() + ". No se permite duplicar el registro de Credibanco");
                }
                objLineByNaturalKey.put(objNaturalKey, prmLine);
                objDateByConsecutive.put(objRow.atrConsecutive(), objRow.atrDate());
                if (objRow.hasCardAmounts()) {
                    objVendorDaysWithCards.add(objVendorDay);
                }
                objRows.add(objRow);
            } catch (RowException objException) {
                objErrors.add(new HistoricalMigrationError(prmLine, objException.atrField, objException.getMessage()));
            }
        }

        ParseResult result() {
            return new ParseResult(List.copyOf(objRows), List.copyOf(objErrors), totalRows);
        }
    }

    private HistoricalMigrationRow buildRow(int prmLine, Map<String, Integer> prmIndexByColumn, List<String> prmCells) {
        LocalDate objDate = parseDate(required(prmIndexByColumn, prmCells, FECHA));
        long objConsecutive = parseConsecutive(required(prmIndexByColumn, prmCells, CONSECUTIVO));
        String objDocument = required(prmIndexByColumn, prmCells, DOCUMENTO_VENDEDOR);
        String objVendorName = required(prmIndexByColumn, prmCells, NOMBRE_VENDEDOR);
        String objShift = required(prmIndexByColumn, prmCells, TURNO);
        Integer objPump = parseInteger(optional(prmIndexByColumn, prmCells, BOMBA), BOMBA);

        BigDecimal objCash = parseDecimal(required(prmIndexByColumn, prmCells, EFECTIVO), EFECTIVO, 2, false);
        BigDecimal objGa = parseDecimal(required(prmIndexByColumn, prmCells, GA), GA, 2, false);
        BigDecimal objCredibanco = parseDecimal(required(prmIndexByColumn, prmCells, CREDIBANCO), CREDIBANCO, 2, false);
        BigDecimal objQr = parseDecimal(required(prmIndexByColumn, prmCells, QR), QR, 2, false);
        BigDecimal objRedemptions = parseDecimal(required(prmIndexByColumn, prmCells, REDENCIONES), REDENCIONES, 2, false);

        BigDecimal objMotor = parseDecimal(required(prmIndexByColumn, prmCells, GALONES_MOTOR), GALONES_MOTOR, 3, false);
        BigDecimal objDiesel = parseDecimal(required(prmIndexByColumn, prmCells, GALONES_DIESEL), GALONES_DIESEL, 3, false);
        BigDecimal objExtra = parseDecimal(required(prmIndexByColumn, prmCells, GALONES_EXTRA), GALONES_EXTRA, 3, false);
        BigDecimal objMaxpro = parseDecimal(required(prmIndexByColumn, prmCells, GALONES_MAXPRO), GALONES_MAXPRO, 3, false);

        BigDecimal objBasket = parseDecimal(required(prmIndexByColumn, prmCells, CANASTILLA_DOMINUS), CANASTILLA_DOMINUS, 2, false);
        BigDecimal objTirilla = parseDecimal(required(prmIndexByColumn, prmCells, DOMINUS_TIRILLA), DOMINUS_TIRILLA, 2, false);

        BigDecimal objTotalDelivered = parseDecimal(optional(prmIndexByColumn, prmCells, TOTAL_ENTREGADO), TOTAL_ENTREGADO, 2, false);
        if (objTotalDelivered == null) {
            objTotalDelivered = objCash.add(objGa).add(objCredibanco).add(objQr).add(objRedemptions);
        }

        BigDecimal objRealDiscrepancy = parseDecimal(optional(prmIndexByColumn, prmCells, DESCUADRE_REAL), DESCUADRE_REAL, 2, true);
        if (objRealDiscrepancy == null) {
            objRealDiscrepancy = objTotalDelivered.subtract(objTirilla);
        }

        String objResultStatus = optional(prmIndexByColumn, prmCells, ESTADO_RESULTADO);
        if (objResultStatus == null) {
            objResultStatus = objRealDiscrepancy.signum() == 0 ? "CUADRA"
                    : objRealDiscrepancy.signum() > 0 ? "SOBRA" : "FALTA";
        } else {
            objResultStatus = objResultStatus.toUpperCase(Locale.ROOT);
            if (!RESULT_STATUSES.contains(objResultStatus)) {
                throw new RowException(ESTADO_RESULTADO, "El estado debe ser CUADRA, SOBRA o FALTA");
            }
        }

        BigDecimal objMastercard = parseDecimal(optional(prmIndexByColumn, prmCells, MASTERCARD), MASTERCARD, 2, false);
        BigDecimal objVisa = parseDecimal(optional(prmIndexByColumn, prmCells, VISA), VISA, 2, false);
        BigDecimal objAmex = parseDecimal(optional(prmIndexByColumn, prmCells, AMEX), AMEX, 2, false);
        BigDecimal objPoints = parseDecimal(optional(prmIndexByColumn, prmCells, PUNTOS_COLOMBIA), PUNTOS_COLOMBIA, 2, false);

        return new HistoricalMigrationRow(prmLine, objDate, objConsecutive, objDocument, objVendorName, objShift,
                objPump, objCash, objGa, objCredibanco, objQr, objRedemptions, objMotor, objDiesel, objExtra, objMaxpro,
                objBasket, objTirilla, objTotalDelivered, objRealDiscrepancy, objResultStatus, objMastercard, objVisa,
                objAmex, objPoints);
    }

    private String required(Map<String, Integer> prmIndexByColumn, List<String> prmCells, String prmColumn) {
        String objValue = optional(prmIndexByColumn, prmCells, prmColumn);
        if (objValue == null) {
            throw new RowException(prmColumn, "El campo " + prmColumn + " es obligatorio");
        }
        return objValue;
    }

    private String optional(Map<String, Integer> prmIndexByColumn, List<String> prmCells, String prmColumn) {
        Integer objIndex = prmIndexByColumn.get(prmColumn);
        if (objIndex == null || objIndex < 0 || objIndex >= prmCells.size()) {
            return null;
        }
        String objValue = prmCells.get(objIndex);
        return objValue == null || objValue.isBlank() ? null : objValue.trim();
    }

    private LocalDate parseDate(String prmRaw) {
        for (DateTimeFormatter objFormatter : DATE_FORMATS) {
            try {
                return LocalDate.parse(prmRaw, objFormatter);
            } catch (DateTimeParseException ignored) {
                // Try the next accepted format.
            }
        }
        throw new RowException(FECHA, "La fecha '" + prmRaw + "' no tiene un formato válido (yyyy-MM-dd o dd/MM/yyyy)");
    }

    private long parseConsecutive(String prmRaw) {
        String objClean = prmRaw.replace(" ", "").replace("\u00A0", "");
        if (objClean.matches("\\d{1,3}([.,]\\d{3})+")) {
            objClean = objClean.replaceAll("[.,]", "");
        }
        if (!objClean.matches("\\d+")) {
            throw new RowException(CONSECUTIVO, "El consecutivo debe ser un número entero mayor que cero");
        }
        long objValue;
        try {
            objValue = Long.parseLong(objClean);
        } catch (NumberFormatException objException) {
            throw new RowException(CONSECUTIVO, "El consecutivo debe ser un número entero mayor que cero");
        }
        if (objValue <= 0) {
            throw new RowException(CONSECUTIVO, "El consecutivo debe ser un número entero mayor que cero");
        }
        return objValue;
    }

    private Integer parseInteger(String prmRaw, String prmColumn) {
        if (prmRaw == null) {
            return null;
        }
        String objClean = prmRaw.replace(" ", "").replace("\u00A0", "");
        if (objClean.matches("\\d{1,3}([.,]\\d{3})+")) {
            objClean = objClean.replaceAll("[.,]", "");
        }
        if (!objClean.matches("\\d+")) {
            throw new RowException(prmColumn, "El campo " + prmColumn + " debe ser un número entero");
        }
        long objValue;
        try {
            objValue = Long.parseLong(objClean);
        } catch (NumberFormatException objException) {
            throw new RowException(prmColumn, "El campo " + prmColumn + " debe ser un número entero");
        }
        if (objValue <= 0 || objValue > Integer.MAX_VALUE) {
            throw new RowException(prmColumn, "El campo " + prmColumn + " debe ser un número entero mayor que cero");
        }
        return (int) objValue;
    }

    private BigDecimal parseDecimal(String prmRaw, String prmColumn, int prmMaxScale, boolean prmAllowNegative) {
        if (prmRaw == null) {
            return null;
        }
        String objClean = prmRaw.trim().replace("\u00A0", "").replace(" ", "");
        objClean = objClean.replaceAll("[^0-9.,\\-]", "");
        if (objClean.isEmpty() || objClean.equals("-") || objClean.equals(".") || objClean.equals(",")) {
            throw new RowException(prmColumn, "El campo " + prmColumn + " debe ser un número válido");
        }
        boolean objNegative = objClean.startsWith("-");
        if (objNegative) {
            objClean = objClean.substring(1);
        }
        objClean = normalizeSeparators(objClean, prmMaxScale);
        BigDecimal objValue;
        try {
            objValue = new BigDecimal(objClean);
        } catch (NumberFormatException objException) {
            throw new RowException(prmColumn, "El campo " + prmColumn + " debe ser un número válido");
        }
        if (objNegative) {
            objValue = objValue.negate();
        }
        if (objValue.signum() < 0 && !prmAllowNegative) {
            throw new RowException(prmColumn, "El campo " + prmColumn + " no puede ser negativo");
        }
        if (objValue.stripTrailingZeros().scale() > prmMaxScale) {
            throw new RowException(prmColumn, "El campo " + prmColumn + " admite máximo " + prmMaxScale + " decimales");
        }
        return objValue.setScale(prmMaxScale, RoundingMode.UNNECESSARY);
    }

    private String normalizeSeparators(String prmValue, int prmMaxScale) {
        String objValue = prmValue;
        int objDots = (int) objValue.chars().filter(prmChar -> prmChar == '.').count();
        int objCommas = (int) objValue.chars().filter(prmChar -> prmChar == ',').count();
        if (objDots > 0 && objCommas > 0) {
            if (objValue.lastIndexOf(',') > objValue.lastIndexOf('.')) {
                return objValue.replace(".", "").replace(',', '.');
            }
            return objValue.replace(",", "");
        }
        if (objDots > 0) {
            if (objDots > 1) {
                return objValue.replace(".", "");
            }
            String objFraction = objValue.substring(objValue.indexOf('.') + 1);
            if (objFraction.length() == 3 && prmMaxScale < 3) {
                return objValue.replace(".", "");
            }
            return objValue;
        }
        if (objCommas > 0) {
            if (objCommas > 1) {
                return objValue.replace(",", "");
            }
            String objFraction = objValue.substring(objValue.indexOf(',') + 1);
            if (objFraction.length() == 3 && prmMaxScale < 3) {
                return objValue.replace(",", "");
            }
            return objValue.replace(',', '.');
        }
        return objValue;
    }

    private static Map<String, String> buildAliases() {
        Map<String, String> objAliases = new HashMap<>();
        alias(objAliases, FECHA, FECHA, "date", "dia");
        alias(objAliases, CONSECUTIVO, CONSECUTIVO, "journal_consecutive", "numero_jornada");
        alias(objAliases, DOCUMENTO_VENDEDOR, DOCUMENTO_VENDEDOR, "documento", "cedula", "vendor_document");
        alias(objAliases, NOMBRE_VENDEDOR, NOMBRE_VENDEDOR, "nombre", "vendor_name");
        alias(objAliases, TURNO, TURNO, "shift", "shift_name");
        alias(objAliases, BOMBA, BOMBA, "pump", "pump_number");
        alias(objAliases, EFECTIVO, EFECTIVO, "cash");
        alias(objAliases, GA, GA, "gastos", "gastos_administrativos");
        alias(objAliases, CREDIBANCO, CREDIBANCO, "tarjeta_credibanco");
        alias(objAliases, QR, QR);
        alias(objAliases, REDENCIONES, REDENCIONES, "redemptions");
        alias(objAliases, GALONES_MOTOR, GALONES_MOTOR, "motor_gallons");
        alias(objAliases, GALONES_DIESEL, GALONES_DIESEL, "diesel_gallons");
        alias(objAliases, GALONES_EXTRA, GALONES_EXTRA, "extra_gallons");
        alias(objAliases, GALONES_MAXPRO, GALONES_MAXPRO, "maxpro_gallons");
        alias(objAliases, CANASTILLA_DOMINUS, CANASTILLA_DOMINUS, "basket_dominus", "basket_dominus_amount");
        alias(objAliases, DOMINUS_TIRILLA, DOMINUS_TIRILLA, "tirilla_dominus");
        alias(objAliases, TOTAL_ENTREGADO, TOTAL_ENTREGADO, "total_delivered");
        alias(objAliases, DESCUADRE_REAL, DESCUADRE_REAL, "real_discrepancy");
        alias(objAliases, ESTADO_RESULTADO, ESTADO_RESULTADO, "result_status");
        alias(objAliases, MASTERCARD, MASTERCARD);
        alias(objAliases, VISA, VISA);
        alias(objAliases, AMEX, AMEX);
        alias(objAliases, PUNTOS_COLOMBIA, PUNTOS_COLOMBIA, "puntos", "points");
        return Map.copyOf(objAliases);
    }

    private static void alias(Map<String, String> prmAliases, String prmCanonical, String... prmNames) {
        for (String objName : prmNames) {
            prmAliases.put(normalizeHeader(objName), prmCanonical);
        }
    }

    private static Map<String, Integer> mapHeaders(List<String> prmCells) {
        Map<String, Integer> objIndexByColumn = new HashMap<>();
        for (int i = 0; i < prmCells.size(); i++) {
            String objHeader = normalizeHeader(prmCells.get(i));
            if (objHeader.isEmpty()) {
                continue;
            }
            objIndexByColumn.putIfAbsent(HEADER_ALIASES.getOrDefault(objHeader, objHeader), i);
        }
        return objIndexByColumn;
    }

    private static List<String> missingColumns(Map<String, Integer> prmIndexByColumn) {
        return REQUIRED_COLUMNS.stream().filter(prmColumn -> !prmIndexByColumn.containsKey(prmColumn)).toList();
    }

    private static ParseResult missingHeaderError(List<String> prmMissing) {
        return ParseResult.error(1, "encabezado", "Faltan columnas obligatorias: " + String.join(", ", prmMissing));
    }

    private static String normalizeHeader(String prmRaw) {
        if (prmRaw == null) {
            return "";
        }
        String objNormalized = Normalizer.normalize(prmRaw, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .trim()
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        return objNormalized;
    }

    private static String normalizeShift(String prmShift) {
        return prmShift == null ? "" : prmShift.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private static boolean isBlank(List<String> prmCells) {
        return prmCells.stream().allMatch(prmCell -> prmCell == null || prmCell.isBlank());
    }

    private static int firstNonBlankLine(String[] prmLines) {
        for (int i = 0; i < prmLines.length; i++) {
            if (!prmLines[i].isBlank()) {
                return i;
            }
        }
        return -1;
    }

    private static int firstNonBlankRow(Sheet prmSheet) {
        for (int i = 0; i <= prmSheet.getLastRowNum(); i++) {
            if (!isBlank(readRow(prmSheet.getRow(i)))) {
                return i;
            }
        }
        return -1;
    }

    private static List<String> readRow(Row prmRow) {
        if (prmRow == null) {
            return List.of();
        }
        int objLastCell = Math.max(prmRow.getLastCellNum(), 0);
        List<String> objCells = new ArrayList<>(objLastCell);
        for (int i = 0; i < objLastCell; i++) {
            objCells.add(cellText(prmRow.getCell(i)));
        }
        return objCells;
    }

    private static String cellText(Cell prmCell) {
        if (prmCell == null) {
            return null;
        }
        CellType objType = prmCell.getCellType() == CellType.FORMULA
                ? prmCell.getCachedFormulaResultType()
                : prmCell.getCellType();
        return switch (objType) {
            case STRING -> prmCell.getStringCellValue();
            case NUMERIC -> {
                if (DateUtil.isCellDateFormatted(prmCell)) {
                    yield prmCell.getLocalDateTimeCellValue().toLocalDate().toString();
                }
                yield BigDecimal.valueOf(prmCell.getNumericCellValue()).stripTrailingZeros().toPlainString();
            }
            case BOOLEAN -> String.valueOf(prmCell.getBooleanCellValue());
            default -> null;
        };
    }

    private static char detectSeparator(String prmHeader) {
        int objCommas = 0;
        int objSemicolons = 0;
        int objTabs = 0;
        boolean objInQuotes = false;
        for (int i = 0; i < prmHeader.length(); i++) {
            char objChar = prmHeader.charAt(i);
            if (objChar == '"') {
                objInQuotes = !objInQuotes;
            } else if (!objInQuotes) {
                if (objChar == ',') {
                    objCommas++;
                } else if (objChar == ';') {
                    objSemicolons++;
                } else if (objChar == '\t') {
                    objTabs++;
                }
            }
        }
        if (objSemicolons > objCommas && objSemicolons >= objTabs) {
            return ';';
        }
        if (objTabs > objCommas && objTabs > objSemicolons) {
            return '\t';
        }
        return ',';
    }

    private static List<String> splitLine(String prmLine, char prmSeparator) {
        List<String> objCells = new ArrayList<>();
        StringBuilder objCurrent = new StringBuilder();
        boolean objInQuotes = false;
        for (int i = 0; i < prmLine.length(); i++) {
            char objChar = prmLine.charAt(i);
            if (objInQuotes) {
                if (objChar == '"') {
                    if (i + 1 < prmLine.length() && prmLine.charAt(i + 1) == '"') {
                        objCurrent.append('"');
                        i++;
                    } else {
                        objInQuotes = false;
                    }
                } else {
                    objCurrent.append(objChar);
                }
            } else if (objChar == '"') {
                objInQuotes = true;
            } else if (objChar == prmSeparator) {
                objCells.add(objCurrent.toString().trim());
                objCurrent.setLength(0);
            } else {
                objCurrent.append(objChar);
            }
        }
        objCells.add(objCurrent.toString().trim());
        return objCells;
    }

    private static final class RowException extends RuntimeException {

        private final String atrField;

        private RowException(String prmField, String prmMessage) {
            super(prmMessage);
            this.atrField = prmField;
        }
    }
}
