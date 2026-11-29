package com.edu.unicauca.gasstation.backend.statistics.infrastructure.listeners;

import com.edu.unicauca.gasstation.backend.sales.DominusPdfTestData;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import static org.assertj.core.api.Assertions.*;

/** Production HTTP + opt-in Angular, only a fresh PostgreSQL 16, no operational seed or protected database. */
@Testcontainers
class DominusDownloadsRealHttpIntegrationTest {
    private static final String DATABASE = "scrum_priority4a_http";
    private static final String ENDPOINT = "/api/v1/sales/dominus/cash-complement";
    private static final Path OUTPUT = Path.of("target/priority4a-real-browser");
    @Container static final PostgreSQLContainer<?> POSTGRES = new com.edu.unicauca.gasstation.backend.statistics.IsolatedPostgresContainer("postgres:16-alpine")
            .withDatabaseName(DATABASE).withReuse(false);
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
    private final ObjectMapper json = new ObjectMapper();
    private final List<Map<String, Object>> evidence = new ArrayList<>();
    private String origin, token;

    @Test void authenticatedAngularDownloadsPreserveOriginalPagesAndUseRecordedExcelValues() throws Exception {
        Files.createDirectories(OUTPUT);
        var datasource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        var jdbc = new JdbcTemplate(datasource);
        assertThat(jdbc.queryForObject("SELECT current_database()", String.class)).isEqualTo(DATABASE);
        try (var app = (ServletWebServerApplicationContext) new SpringApplicationBuilder(ShiftSaleHistoryHttpIntegrationTest.ProductionApplication.class).run(
                "--server.address=127.0.0.1", "--server.port=0", "--spring.profiles.active=default",
                "--spring.datasource.url=" + POSTGRES.getJdbcUrl(), "--spring.datasource.username=" + POSTGRES.getUsername(), "--spring.datasource.password=" + POSTGRES.getPassword(),
                "--spring.jpa.hibernate.ddl-auto=validate", "--spring.jpa.show-sql=false", "--spring.flyway.locations=classpath:db/migration",
                "--springdoc.swagger-ui.path=/swagger-ui.html", "--springdoc.api-docs.path=/v3/api-docs",
                "--app.admin.username=priority4a_admin", "--app.admin.password=Disposable-P4a-only!", "--backup.restore-enabled=false",
                "--statistics.shift-sales.recovery.enabled=false", "--spring.modulith.events.republish-outstanding-events-on-restart=false")) {
            origin = "http://127.0.0.1:" + app.getWebServer().getPort();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM journals", Integer.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM statistics_shift_sale", Integer.class)).isZero();
            var login = http.send(HttpRequest.newBuilder(URI.create(origin + "/api/v1/auth/login")).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"priority4a_admin\",\"password\":\"Disposable-P4a-only!\"}")).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(login.statusCode()).isEqualTo(200); token = json.readTree(login.body()).path("token").asText(); assertThat(token).isNotBlank();
            ObjectNode payload = (ObjectNode) json.readTree(DominusPdfTestData.sampleJson());
            ((ObjectNode)payload.path("header")).put("reportDate", "2026-10-24").put("stationCode", "TEST").put("stationName", "TEST ONLY - DOMINUS").put("administrator", "TEST ONLY");
            ((ObjectNode)payload.path("lubricantSales").path("oils")).put("amount", new BigDecimal("999999999999.99"));
            ((ObjectNode)payload.path("lubricantSales")).put("total", new BigDecimal("-12.30"));
            byte[] original = DominusPdfTestData.originalPdf();
            Files.write(OUTPUT.resolve("original.pdf"), original);
            Files.writeString(OUTPUT.resolve("invalid.pdf"), "%PDF-1.7\nbroken");
            Files.writeString(OUTPUT.resolve("complement-test.json"), payload.toString());
            multipart(original, payload.toString(), "original.pdf", null, 403);
            multipart(new byte[0], payload.toString(), "original.pdf", token, 400);
            multipart(Files.readAllBytes(OUTPUT.resolve("invalid.pdf")), payload.toString(), "original.pdf", token, 400);
            multipart(original, "{}", "original.pdf", token, 400);
            multipart(original, payload.toString(), "original.txt", token, 415);
            var excessive = payload.deepCopy(); ((ObjectNode)excessive.path("lubricantSales")).put("total", new BigDecimal("1.001"));
            multipart(original, excessive.toString(), "original.pdf", token, 400);
            var overflow = payload.deepCopy(); var expenses = ((ObjectNode)overflow.path("expenses")).putArray("rows");
            for (int i=0;i<20;i++) expenses.addObject().put("concept", "TEST ONLY long row").putObject("values").put("amount", 0);
            multipart(original, overflow.toString(), "original.pdf", token, 422);
            var response = multipart(original, payload.toString(), "original.pdf", token, 200);
            assertThat(response.headers().firstValue("Content-Type")).contains("application/pdf");
            assertThat(response.headers().firstValue("Content-Disposition").orElseThrow()).contains("dominus-2026-10-24-complemento.pdf");
            assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
            verifyPdf(original, response.body());
            // Synthetic October fixtures, explicit recorded prices. No August seed or current price lookup.
            UUID close = UUID.randomUUID();
            jdbc.update("INSERT INTO vendor_shift_closes(id,journal_date,vendor_document,vendor_name,shift_name,cash,total_delivered,basket_dominus_amount,dominus_tirilla,gallons_motor,result_status) VALUES (?,DATE '2026-10-24','TEST-ONLY','TEST ONLY seller','DIA',22.22,22.22,22.22,22.22,10,'CUADRA')", close);
            jdbc.update("INSERT INTO vendor_close_products(vendor_shift_close_id,sku,product_name,category,units_sold,unit_price,total_amount) VALUES (?,'TEST-OIL','TEST ONLY oil','LUBRICANTE',2,11.11,22.22)", close);
            jdbc.update("INSERT INTO tank(code,name,fuel_type,max_capacity_gallons,max_height_cm,tolerance_cm) VALUES ('TEST-P4A','TEST ONLY tank','MOTOR',1000,100,0)");
            jdbc.update("INSERT INTO tank_measurement(journal_date,measured_at) VALUES (DATE '2026-10-23',TIMESTAMP '2026-10-23 18:00:00'),(DATE '2026-10-24',TIMESTAMP '2026-10-24 18:00:00')");
            jdbc.update("INSERT INTO tank_reading(measurement_id,tank_id,height_cm,volume_gallons) SELECT m.id,t.id,10,CASE WHEN m.journal_date=DATE '2026-10-23' THEN 100 ELSE 90 END FROM tank_measurement m CROSS JOIN tank t WHERE t.code='TEST-P4A'");
            String fingerprint = jdbc.queryForObject("SELECT md5(string_agg(row_to_json(t)::text,'' ORDER BY id)) FROM vendor_shift_closes t", String.class);
            if (Boolean.getBoolean("priority4a.browser")) {
                runFrontend();
                verifyPdf(original, Files.readAllBytes(OUTPUT.resolve("browser-download.pdf")));
                for (String file : List.of("browser-sales.xlsx", "browser-lubricants.xlsx", "browser-variation.xlsx", "browser-complement.xlsx")) {
                    try (var workbook = new XSSFWorkbook(OUTPUT.resolve(file).toFile())) { assertThat(workbook.getNumberOfSheets()).isPositive(); }
                }
                try (var workbook = new XSSFWorkbook(OUTPUT.resolve("browser-lubricants.xlsx").toFile())) {
                    var cells = new ArrayList<String>(); var numbers = new ArrayList<Double>();
                    for (var sheet : workbook) for (var row : sheet) for (var cell : row) {
                        cells.add(cell.toString()); if (cell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC) numbers.add(cell.getNumericCellValue());
                    }
                    assertThat(cells.toString()).contains("TEST ONLY oil"); assertThat(numbers).contains(11.11, 22.22);
                }
            }
            assertThat(jdbc.queryForObject("SELECT md5(string_agg(row_to_json(t)::text,'' ORDER BY id)) FROM vendor_shift_closes t", String.class)).isEqualTo(fingerprint);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM journals", Integer.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM statistics_shift_sale", Integer.class)).isZero();
            Files.writeString(OUTPUT.resolve("http-results.json"), json.writerWithDefaultPrettyPrinter().writeValueAsString(evidence));
        }
    }

    private HttpResponse<byte[]> multipart(byte[] file, String data, String name, String authorization, int expected) throws Exception {
        String boundary = "DominusTest" + UUID.randomUUID().toString().replace("-", "");
        var bytes = new ByteArrayOutputStream();
        bytes.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\""+name+"\"\r\nContent-Type: application/pdf\r\n\r\n").getBytes(StandardCharsets.UTF_8)); bytes.write(file);
        bytes.write(("\r\n--"+boundary+"\r\nContent-Disposition: form-data; name=\"data\"\r\nContent-Type: application/json\r\n\r\n"+data+"\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));
        var request = HttpRequest.newBuilder(URI.create(origin+ENDPOINT)).timeout(Duration.ofSeconds(30)).header("Content-Type", "multipart/form-data; boundary="+boundary);
        if (authorization != null) request.header("Authorization", "Bearer "+authorization);
        var response = http.send(request.POST(HttpRequest.BodyPublishers.ofByteArray(bytes.toByteArray())).build(), HttpResponse.BodyHandlers.ofByteArray());
        assertThat(response.statusCode()).as("%s: %s", name, expected==200?"PDF":new String(response.body(),StandardCharsets.UTF_8)).isEqualTo(expected);
        evidence.add(Map.of("file", name, "expected", expected, "status", response.statusCode())); return response;
    }
    private void verifyPdf(byte[] original, byte[] generated) throws Exception {
        try (var before = Loader.loadPDF(original); var after = Loader.loadPDF(generated)) {
            assertThat(before.getNumberOfPages()).isEqualTo(2); assertThat(after.getNumberOfPages()).isEqualTo(3);
            var beforeRenderer = new PDFRenderer(before); var afterRenderer = new PDFRenderer(after);
            for (int i=0;i<2;i++) {
                assertThat(after.getPage(i).getMediaBox().getCOSArray().toFloatArray()).isEqualTo(before.getPage(i).getMediaBox().getCOSArray().toFloatArray());
                assertThat(after.getPage(i).getRotation()).isEqualTo(before.getPage(i).getRotation());
                assertThat(after.getPage(i).getContents().readAllBytes()).isEqualTo(before.getPage(i).getContents().readAllBytes());
                var image=beforeRenderer.renderImageWithDPI(i,72);var actual=afterRenderer.renderImageWithDPI(i,72);
                assertThat(actual.getRGB(0,0,image.getWidth(),image.getHeight(),null,0,image.getWidth())).isEqualTo(image.getRGB(0,0,image.getWidth(),image.getHeight(),null,0,image.getWidth()));
            }
            var text=new PDFTextStripper();text.setStartPage(3);text.setEndPage(3);
            assertThat(text.getText(after).replaceAll("\\s+", " ")).contains("TEST ONLY - DOMINUS", "999.999.999.999,99", "-12,30", "DOMINUS");
        }
    }
    private void runFrontend() throws Exception {
        var process = new ProcessBuilder("node", Path.of("../frontend/scripts/priority4a-real.visual.mjs").toAbsolutePath().normalize().toString(), origin)
                .redirectErrorStream(true).redirectOutput(OUTPUT.resolve("process.log").toFile());
        process.environment().put("PRIORITY4A_DISPOSABLE_DATABASE",DATABASE);process.environment().put("PRIORITY4A_TEST_TOKEN",token);
        process.environment().put("PRIORITY4A_ORIGINAL_PDF",OUTPUT.resolve("original.pdf").toAbsolutePath().toString());
        process.environment().put("PRIORITY4A_INVALID_PDF",OUTPUT.resolve("invalid.pdf").toAbsolutePath().toString());
        process.environment().put("PRIORITY4A_PAYLOAD",OUTPUT.resolve("complement-test.json").toAbsolutePath().toString());
        var child=process.start();boolean done=child.waitFor(150,TimeUnit.SECONDS);
        if(!done){child.descendants().forEach(ProcessHandle::destroyForcibly);child.destroyForcibly();}
        assertThat(done).as("Browser timeout").isTrue();assertThat(child.exitValue()).as(Files.readString(OUTPUT.resolve("process.log"))).isZero();
    }
}
