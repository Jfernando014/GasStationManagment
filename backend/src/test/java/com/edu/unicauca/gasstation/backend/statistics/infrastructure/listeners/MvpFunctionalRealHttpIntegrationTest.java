package com.edu.unicauca.gasstation.backend.statistics.infrastructure.listeners;

import com.fasterxml.jackson.databind.*;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import static org.assertj.core.api.Assertions.*;

/** Production HTTP and opt-in Angular: fresh PG16, synthetic October only, no operational seed. */
@Testcontainers
class MvpFunctionalRealHttpIntegrationTest {
    private static final String DATABASE = "scrum_mvp_http", DATE = "2026-10-24", PERFORMANCE = "/api/v1/statistics/seller-performance";
    private static final Path OUTPUT = Path.of("target/mvp-real-browser");
    @Container static final PostgreSQLContainer<?> POSTGRES = new com.edu.unicauca.gasstation.backend.statistics.IsolatedPostgresContainer("postgres:16-alpine").withDatabaseName(DATABASE).withReuse(false);
    private final ObjectMapper json = new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
    private final List<Map<String,Object>> evidence = new ArrayList<>();
    private String origin, token;

    @Test void angularTargetsProfilesIndicatorsAndExportsUsePersistentProductionContracts() throws Exception {
        Files.createDirectories(OUTPUT);
        var jdbc = new JdbcTemplate(new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        assertThat(jdbc.queryForObject("SELECT current_database()", String.class)).isEqualTo(DATABASE);
        try (var app = (ServletWebServerApplicationContext) new SpringApplicationBuilder(ShiftSaleHistoryHttpIntegrationTest.ProductionApplication.class).run(
            "--server.address=127.0.0.1", "--server.port=0", "--spring.profiles.active=default",
            "--spring.datasource.url="+POSTGRES.getJdbcUrl(), "--spring.datasource.username="+POSTGRES.getUsername(), "--spring.datasource.password="+POSTGRES.getPassword(),
            "--spring.jpa.hibernate.ddl-auto=validate", "--spring.jpa.show-sql=false", "--spring.flyway.locations=classpath:db/migration",
            "--springdoc.swagger-ui.path=/swagger-ui.html", "--springdoc.api-docs.path=/v3/api-docs", "--app.admin.username=mvp_admin", "--app.admin.password=Disposable-Mvp-only!",
            "--backup.restore-enabled=false", "--statistics.shift-sales.recovery.enabled=false", "--spring.modulith.events.republish-outstanding-events-on-restart=false")) {
            origin = "http://127.0.0.1:"+app.getWebServer().getPort();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM journals", Integer.class)).isZero();
            request("GET", "/api/v1/sales/targets?year=2026", null, 403);
            request("POST", "/api/v1/sales/distribution-profiles", Map.of(), 403);
            binary("/api/v1/reports/balance?from="+DATE+"&to="+DATE, 403);
            token = request("POST", "/api/v1/auth/login", Map.of("username", "mvp_admin", "password", "Disposable-Mvp-only!"), 200).path("token").asText();
            assertThat(token).isNotBlank();
            var catalog = request("GET", "/api/shifts/catalog", null, 200);
            String role = null;
            for (var code : catalog) if (code.path("code").asText().equals("DIA")) role = code.path("role").path("id").asText();
            assertThat(role).isNotBlank();
            var workers = new ArrayList<JsonNode>();
            for (int i=0; i<2; i++) {
                var worker = request("POST", "/api/workers", Map.of("fullName", i==0?"Test Only Mvp Day":"Test Only Mvp Night", "document", "9900000"+i, "roleId", role), 201);
                workers.add(worker);
                jdbc.update("INSERT INTO shift_assignment(worker_id,work_date,shift_code_id,origin) SELECT ?::uuid,d::date,s.id,'MANUAL' FROM generate_series(DATE '2026-10-01',DATE '2026-10-31',INTERVAL '1 day') d CROSS JOIN shift_code s WHERE s.code=?", worker.path("id").asText(), i==0?"DIA":"NOCHE");
            }
            var product = request("POST", "/api/v1/inventory/products", Map.of("code", "MVP-TEST", "name", "TEST ONLY recorded additive", "category", "ADITIVO", "price", new BigDecimal("12.50"), "active", true), 201);
            request("POST", "/api/v1/incentives/rules", Map.of("productId", product.path("id").asLong(), "valuePerUnit", 1000, "validFrom", "2026-10-01", "reason", "TEST ONLY approval"), 201);
            long journal = request("POST", "/api/v1/journals/open?date="+DATE, null, 200).path("id").asLong();
            request("POST", "/api/shifts/day-staff/"+DATE+"/confirmation", Map.of("novelties", List.of()), 200);
            var staff = request("GET", "/api/v1/sales/vendor-closes/assigned-staff?date="+DATE, null, 200);
            assertThat(staff.size()).isEqualTo(2);
            var closes = json.createArrayNode(); int index=0;
            for (var seller : staff) {
                var item = closes.addObject();
                item.put("vendorDocument", seller.path("document").asText()); item.put("vendorName", seller.path("name").asText()); item.put("shiftName", seller.path("shiftName").asText()); item.set("pumpNumber", seller.path("pumpNumber"));
                for (String key : List.of("ga","credibanco","qr","redemptions","gallonsDiesel","gallonsExtra","gallonsMaxpro")) item.put(key,0);
                item.put("cash",80); item.put("totalDelivered",80); item.put("dominusTirilla",100); item.put("gallonsMotor",new BigDecimal("12.345")); item.put("basketDominusAmount",25);
                var lines = item.putArray("products");
                if (index++==0) lines.addObject().put("sku","MVP-TEST").put("productName","TEST ONLY recorded additive").put("category","ADITIVO").put("unitsSold",2).put("unitPrice",new BigDecimal("12.50")).put("totalAmount",25);
            }
            request("POST", "/api/v1/sales/vendor-closes?date="+DATE, Map.of("journalDate",DATE,"closes",closes),200);
            request("POST", "/api/v1/journals/"+journal+"/close", null, 200);
            org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(25)).untilAsserted(() -> {
                assertThat(jdbc.queryForObject("SELECT count(*) FROM statistics_shift_sale WHERE journal_date=DATE '2026-10-24'",Integer.class)).isEqualTo(2);
                assertThat(jdbc.queryForObject("SELECT count(*) FROM incentive_additive_sale WHERE journal_date=DATE '2026-10-24'",Integer.class)).isEqualTo(1);
            });
            for (String code : List.of("DIA","NOCHE")) request("POST",PERFORMANCE+"/parameters/classifications",Map.of("workedCode",code,"from",DATE,"to",DATE,"period",code.equals("DIA")?"DAY":"NIGHT","source","TEST ONLY approved scenario"),201);
            for (String measure : List.of("FUEL_GALLONS","BASKET_COP")) {
                for (var worker : workers) request("POST",PERFORMANCE+"/parameters/targets",Map.of("workerId",worker.path("id").asText(),"from",DATE,"to",DATE,"measure",measure,"unit",measure.equals("FUEL_GALLONS")?"GALLONS":"COP","amount",100,"source","TEST ONLY individual approval"),201);
                for (String period : List.of("DAY","NIGHT")) request("POST",PERFORMANCE+"/parameters/multipliers",Map.of("from",DATE,"to",DATE,"measure",measure,"period",period,"unit","DIMENSIONLESS","multiplier",new BigDecimal("1.25"),"source","TEST ONLY factor approval"),201);
            }
            request("POST", "/api/v1/sales/targets",Map.of("year",2026,"month",10,"category","BASKET","unit","GALLONS","value",1),400);
            var profile = json.createObjectNode(); profile.put("name","TEST ONLY invalid"); profile.put("source","TEST ONLY"); profile.set("hourlyWeights",json.valueToTree(Collections.nCopies(24,1))); profile.set("historicalDailyGallons",json.valueToTree(Map.of("MONDAY",1,"TUESDAY",1,"WEDNESDAY",1,"THURSDAY",1,"FRIDAY",1,"SATURDAY",1,"SUNDAY",1))); profile.putArray("supportShiftCodes"); profile.put("titularShare",1);profile.put("supportShare",1);profile.put("referenceTitularShare",1);profile.put("referenceSupportShare",0);
            request("POST", "/api/v1/sales/distribution-profiles",profile,400);
            request("PUT", "/api/v1/inventory/products/"+product.path("id").asText(),Map.of("code","MVP-TEST","name","TEST ONLY current catalog changed","category","ADITIVO","price",new BigDecimal("999.99"),"active",true),200);
            var stored = request("GET","/api/v1/sales/vendor-closes?date="+DATE,null,200);
            assertThat(stored.findValues("unitPrice").getFirst().decimalValue()).isEqualByComparingTo("12.50");
            assertThat(request("GET","/api/v1/incentives/monthly/2026-10",null,200).path("vendors").get(0).path("monthTotal").asInt()).isEqualTo(2000);
            String history = jdbc.queryForObject("SELECT md5(string_agg(row_to_json(t)::text,'' ORDER BY id)) FROM statistics_shift_sale t",String.class);
            if (Boolean.getBoolean("mvp.browser")) {
                runFrontend();
                assertThat(jdbc.queryForObject("SELECT count(*) FROM sales_targets WHERE target_year=2026",Integer.class)).isEqualTo(3);
                for (String file : List.of("browser-performance.xlsx","browser-compliance.xlsx","browser-distribution.xlsx","browser-closes.xlsx")) {
                    try(var workbook=new XSSFWorkbook(OUTPUT.resolve(file).toFile())) { assertThat(workbook.getNumberOfSheets()).isGreaterThanOrEqualTo(3); }
                }
                try(var deck=new XMLSlideShow(Files.newInputStream(OUTPUT.resolve("browser-operational.pptx")))) { assertThat(deck.getSlides()).isNotEmpty(); }
            }
            assertThat(jdbc.queryForObject("SELECT md5(string_agg(row_to_json(t)::text,'' ORDER BY id)) FROM statistics_shift_sale t",String.class)).isEqualTo(history);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM journals WHERE journal_date BETWEEN DATE '2026-08-01' AND DATE '2026-08-31'",Integer.class)).isZero();
            Files.writeString(OUTPUT.resolve("http-results.json"),json.writerWithDefaultPrettyPrinter().writeValueAsString(evidence));
        }
    }
    private JsonNode request(String method,String path,Object body,int expected) throws Exception {
        var builder=HttpRequest.newBuilder(URI.create(origin+path)).timeout(Duration.ofSeconds(30)).header("Content-Type","application/json"); if(token!=null)builder.header("Authorization","Bearer "+token);
        var response=http.send(builder.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("%s %s: %s",method,path,response.body()).isEqualTo(expected);
        if(!path.contains("auth/login"))evidence.add(Map.of("method",method,"path",path,"status",response.statusCode()));
        return response.body().isBlank()?json.nullNode():json.readTree(response.body());
    }
    private void binary(String path,int expected) throws Exception {
        var builder=HttpRequest.newBuilder(URI.create(origin+path));if(token!=null)builder.header("Authorization","Bearer "+token);
        assertThat(http.send(builder.GET().build(),HttpResponse.BodyHandlers.ofByteArray()).statusCode()).isEqualTo(expected);
    }
    private void runFrontend() throws Exception {
        var process=new ProcessBuilder("node",Path.of("../frontend/scripts/mvp-real.visual.mjs").toAbsolutePath().normalize().toString(),origin).redirectErrorStream(true).redirectOutput(OUTPUT.resolve("process.log").toFile());
        process.environment().put("MVP_DISPOSABLE_DATABASE",DATABASE);process.environment().put("MVP_TEST_TOKEN",token);
        var child=process.start();boolean done=child.waitFor(240,TimeUnit.SECONDS);if(!done){child.descendants().forEach(ProcessHandle::destroyForcibly);child.destroyForcibly();}
        assertThat(done).as("Browser timeout").isTrue();assertThat(child.exitValue()).as(Files.readString(OUTPUT.resolve("process.log"))).isZero();
    }
}
