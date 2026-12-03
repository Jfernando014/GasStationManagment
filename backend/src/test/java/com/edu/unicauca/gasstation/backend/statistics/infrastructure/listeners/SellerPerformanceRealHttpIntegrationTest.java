package com.edu.unicauca.gasstation.backend.statistics.infrastructure.listeners;

import com.fasterxml.jackson.databind.*;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.AfterAll;
import com.edu.unicauca.gasstation.backend.statistics.DisposablePerformancePostgres;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import static org.assertj.core.api.Assertions.*;

/** Only this fresh disposable database receives the seed ONCE. Parameters are TEST approvals, never defaults. */
class SellerPerformanceRealHttpIntegrationTest {
    private static final String DATABASE="scrum_priority3_http", BASE="/api/v1/statistics/seller-performance";
    static final DisposablePerformancePostgres POSTGRES=new DisposablePerformancePostgres(DATABASE);
    @BeforeAll static void startDisposablePostgres() throws Exception { POSTGRES.start(); }
    @AfterAll static void stopDisposablePostgres() throws Exception { POSTGRES.close(); }
    private final ObjectMapper json=new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    private final HttpClient http=HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
    private final List<Map<String,Object>> evidence=new ArrayList<>();
    private JdbcTemplate jdbc; private ServletWebServerApplicationContext app; private String origin,token;
    @TestConfiguration(proxyBeanMethods=false) static class ControlledClockTestConfiguration {
        @Bean @Primary Clock performanceTestClock(){return Clock.fixed(Instant.parse("2026-08-28T17:00:00Z"),ZoneId.of("America/Bogota"));}
    }
    @Test void approvedPersistentInputsEnableAugustDayWeekMonthAndSurviveRestartWithoutChangingHistory() throws Exception {
        var datasource=new DriverManagerDataSource(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword());jdbc=new JdbcTemplate(datasource);
        assertThat(jdbc.queryForObject("SELECT current_database()",String.class)).isEqualTo(DATABASE);
        Flyway.configure().dataSource(datasource).target("49").load().migrate();
        try(var connection=datasource.getConnection()){ScriptUtils.executeSqlScript(connection,new EncodedResource(new ClassPathResource("db/seed/R__seed_august_2026_operational_data.sql"),StandardCharsets.UTF_8));}
        assertThat(jdbc.queryForObject("SELECT count(*) FROM statistics_shift_sale",Integer.class)).isEqualTo(78);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM journals",Integer.class)).isEqualTo(28);
        String fingerprint=fingerprint();var checksums=jdbc.queryForList("SELECT version,checksum FROM flyway_schema_history ORDER BY installed_rank");
        try {
            start();login();
            assertThat(jdbc.queryForList("SELECT version,checksum FROM flyway_schema_history WHERE version::int <= 49 ORDER BY installed_rank")).isEqualTo(checksums);
            var initial=report("2026-08-01","2026-08-31","FUEL_GALLONS");
            assertThat(initial.path("compliance").path("sellers").size()).isEqualTo(4);
            assertThat(initial.path("compliance").path("reason").asText()).isEqualTo("INCOMPLETE_CALCULATIONS");
            assertThat(initial.path("comparison").path("sellers").isEmpty()).isFalse();
            assertThat(initial.path("compliance").path("coverage").get(30).path("status").asText()).isEqualTo("FUTURE");
            assertThat(request("GET",BASE+"/parameters?from=2026-08-01&to=2026-08-31",null,200).path("targets").isEmpty()).isTrue();
            var workers=jdbc.queryForList("SELECT DISTINCT worker_id::text FROM statistics_shift_sale ORDER BY worker_id::text",String.class);
            String worker=jdbc.queryForList("SELECT worker_id::text FROM statistics_shift_sale WHERE journal_date='2026-08-03' ORDER BY worker_id::text",String.class).getFirst();
            var invalid=target(worker,"2026-08-01","2026-08-31","FUEL_GALLONS","1");invalid.put("unit","COP");register("targets",invalid,400);
            for(String amount:List.of("-1","0.0000000000001","1000000000000000000")){register("targets",target(worker,"2026-08-01","2026-08-31","FUEL_GALLONS",amount),400);}
            var noSource=target(worker,"2026-08-01","2026-08-31","FUEL_GALLONS","1");noSource.put("source"," ");register("targets",noSource,400);
            var codes=jdbc.queryForList("SELECT DISTINCT worked_code FROM statistics_shift_sale",String.class);
            // Review against the known seed's exact code periods, then explicitly register these TEST-only mappings.
            var reviewedCodes=Map.of("DIA","DAY","DIA6","DAY","9-6","DAY","NOCHE","NIGHT","12-7","DAY","6-9y5-9","DAY","2-9pm","DAY","6-9am","DAY","2-6pm","DAY","6-9y2-6","DAY");
            for(String code:codes){assertThat(reviewedCodes).containsKey(code);register("classifications",Map.of("workedCode",code,"from","2026-08-01","to","2026-08-31","period",reviewedCodes.get(code),"source","TEST ONLY: reviewed August seed code classification"),201);}
            register("classifications",Map.of("workedCode",codes.getFirst(),"from","2026-08-02","to","2026-08-04","period","DAY","source","TEST overlap"),400);
            var comparable=report("2026-08-01","2026-08-31","FUEL_GALLONS");
            assertThat(comparable.path("comparison").path("availability").asText()).isEqualTo("AVAILABLE");
            assertThat(comparable.path("normalization").path("availability").asText()).isEqualTo("AVAILABLE");
            assertThat(comparable.path("normalization").path("sellers").findValuesAsText("multiplierSource"))
                    .allMatch(source -> source.contains("PARTIAL_HISTORY"));
            assertThat(comparable.path("comparison").path("sellers").findValuesAsText("dayType")).contains("HOLIDAY","REGULAR");
            for(String measure:List.of("FUEL_GALLONS","BASKET_COP")){
                for(var dates:List.of(List.of("2026-08-03","2026-08-03"),List.of("2026-08-03","2026-08-09"),List.of("2026-08-01","2026-08-31"))){
                    for(String id:workers)register("targets",target(id,dates.getFirst(),dates.getLast(),measure,"1000"),201);
                    for(String period:List.of("DAY","NIGHT"))register("multipliers",Map.of("from",dates.getFirst(),"to",dates.getLast(),"measure",measure,"period",period,"unit","DIMENSIONLESS","multiplier",new BigDecimal(period.equals("DAY")?"1.25":"1.5"),"source","TEST ONLY: explicit approved multiplication fixture"),201);
                    var response=report(dates.getFirst(),dates.getLast(),measure);
                    assertThat(response.path("normalization").path("availability").asText()).isEqualTo("AVAILABLE");
                    boolean missingClose=false;for(var row:response.path("compliance").path("sellers"))if(row.path("sales").isNull())missingClose=true;
                    assertThat(response.path("compliance").path("availability").asText()).as("compliance"+dates).isEqualTo(missingClose?"PARTIAL":"AVAILABLE");
                    assertThat(response.path("comparison").path("availability").asText()).isIn("AVAILABLE","PARTIAL");
                    for(var row:response.path("comparison").path("sellers"))if(row.path("availability").asText().equals("UNAVAILABLE")){
                        assertThat(row.path("reason").asText()).isEqualTo("ZERO_BASELINE");assertThat(row.path("stationSales").decimalValue()).isZero();assertThat(row.path("relativePercent").isNull()).isTrue();
                    }
                    for(var row:response.path("compliance").path("sellers")){
                        assertThat(row.path("target").decimalValue()).isEqualByComparingTo("1000");
                        if(row.path("sales").isNull()) {
                            assertThat(row.path("recordedName").isNull()).isTrue();assertThat(row.path("reason").asText()).isEqualTo("NO_CONFIRMED_SELLER_CLOSES");
                            assertThat(row.path("ratio").isNull()).isTrue();assertThat(row.path("percent").isNull()).isTrue();continue;
                        }
                        var expected=row.path("sales").decimalValue().multiply(new BigDecimal("100")).divide(new BigDecimal("1000"),2,java.math.RoundingMode.HALF_EVEN);
                        assertThat(row.path("percent").decimalValue()).isEqualByComparingTo(expected);
                    }
                }
            }
            // A different period never borrows the monthly target or factors.
            var partialPeriod=report("2026-08-01","2026-08-28","FUEL_GALLONS");
            assertThat(partialPeriod.path("compliance").path("sellers").get(0).path("reason").asText()).isEqualTo("TARGET_NOT_PROVIDED");
            assertThat(partialPeriod.path("comparison").path("availability").asText()).isEqualTo("AVAILABLE");
            var revision=register("targets",target(worker,"2026-08-01","2026-08-31","FUEL_GALLONS","2000.123456789012"),201);
            assertThat(revision.path("created_by").asText()).isEqualTo("priority3_admin");
            var revised=report("2026-08-01","2026-08-31","FUEL_GALLONS");
            for(var row:revised.path("compliance").path("sellers"))if(row.path("workerId").asText().equals(worker))assertThat(row.path("target").decimalValue()).isEqualByComparingTo("2000.123456789012");
            register("targets",target(worker,"2026-08-03","2026-08-03","FUEL_GALLONS","0"),201);
            assertThat(report("2026-08-03","2026-08-03","FUEL_GALLONS").path("compliance").path("sellers").findValuesAsText("reason")).contains("ZERO_TARGET");
            register("targets",target(worker,"2026-08-03","2026-08-03","FUEL_GALLONS","1000"),201);
            assertThat(report("2026-09-01","2026-09-30","FUEL_GALLONS").path("compliance").path("reason").asText()).isEqualTo("FUTURE_PERIOD");
            assertThat(report("2026-07-01","2026-07-02","FUEL_GALLONS").path("compliance").path("reason").asText()).isEqualTo("HISTORY_INCOMPLETE");
            String adminToken=token;
            token=null;request("GET",BASE+"/parameters?from=2026-08-01&to=2026-08-31",null,403);token=adminToken;
            assertThat(fingerprint()).isEqualTo(fingerprint);
            if(Boolean.getBoolean("sr17.browser")) {
                request("POST","/api/v1/sales/distribution-profiles",com.edu.unicauca.gasstation.backend.sales.SalesTargetDistributionTestData.workbook(),201);
                int titular=0;
                for(var person:request("GET","/api/workers",null,200)) {
                    String code=person.path("roleName").asText().equals("APOYO")?"6-9am":titular++==0?"DIA":"NOCHE";
                    request("PUT","/api/shifts/schedule/assignments/range",Map.of("workerId",person.path("id").asText(),"from","2027-08-01","to","2027-08-31","shiftCode",code,"leaveSundaysAsRest",false),200);
                }
                runFrontend();
            } else if(Boolean.getBoolean("priority3.browser"))runFrontend();
            app.close();start();login();assertThat(app.getBean(Flyway.class).migrate().migrationsExecuted).isZero();
            assertThat(report("2026-08-01","2026-08-31","FUEL_GALLONS").path("normalization").path("availability").asText()).isEqualTo("AVAILABLE");
            assertThat(fingerprint()).isEqualTo(fingerprint);
            Files.writeString(Path.of("target/priority3-http-results.json"),json.writerWithDefaultPrettyPrinter().writeValueAsString(evidence));
        }finally{if(app!=null)app.close();}
    }
    private Map<String,Object> target(String worker,String from,String to,String measure,String amount){return new HashMap<>(Map.of("workerId",worker,"from",from,"to",to,"measure",measure,"unit",measure.equals("FUEL_GALLONS")?"GALLONS":"COP","amount",new BigDecimal(amount),"source","TEST ONLY: explicit individual target approval"));}
    private JsonNode register(String kind,Object body,int status)throws Exception{return request("POST",BASE+"/parameters/"+kind,body,status);}
    private JsonNode report(String from,String to,String measure)throws Exception{return request("GET",BASE+"?from="+from+"&to="+to+"&measure="+measure+"&outputScale=2",null,200);}
    private void start(){
        assertThat(jdbc.queryForObject("SELECT current_database()",String.class)).isEqualTo(DATABASE);
        app=(ServletWebServerApplicationContext)new SpringApplicationBuilder(ShiftSaleHistoryHttpIntegrationTest.ProductionApplication.class,ControlledClockTestConfiguration.class).run(
            "--server.address=127.0.0.1","--server.port=0","--spring.datasource.url="+POSTGRES.getJdbcUrl(),"--spring.datasource.username="+POSTGRES.getUsername(),"--spring.datasource.password="+POSTGRES.getPassword(),
            "--spring.jpa.hibernate.ddl-auto=validate","--spring.jpa.show-sql=false","--spring.flyway.locations=classpath:db/migration","--springdoc.swagger-ui.path=/swagger-ui.html","--springdoc.api-docs.path=/v3/api-docs",
            "--app.admin.username=priority3_admin","--app.admin.password=Disposable-only-P3!","--backup.restore-enabled=false","--statistics.shift-sales.recovery.enabled=false","--spring.modulith.events.republish-outstanding-events-on-restart=false");
        origin="http://127.0.0.1:"+app.getWebServer().getPort();token=null;
    }
    private void login()throws Exception{token=request("POST","/api/v1/auth/login",Map.of("username","priority3_admin","password","Disposable-only-P3!"),200).path("token").asText();assertThat(token).isNotBlank();}
    private JsonNode request(String method,String path,Object body,int expected)throws Exception{
        var builder=HttpRequest.newBuilder(URI.create(origin+path)).timeout(Duration.ofSeconds(30)).header("Content-Type","application/json");if(token!=null)builder.header("Authorization","Bearer "+token);
        var response=http.send(builder.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("%s %s: %s",method,path,response.body()).isEqualTo(expected);
        var parsed=response.body().isBlank()?json.nullNode():json.readTree(response.body());if(!path.contains("auth/login"))evidence.add(Map.of("method",method,"path",path,"status",expected,"response",parsed));return parsed;
    }
    private String fingerprint(){return jdbc.queryForObject("SELECT md5(string_agg(row_to_json(t)::text,'' ORDER BY row_to_json(t)::text)) FROM (SELECT * FROM statistics_shift_sale) t",String.class);}
    private void runFrontend()throws Exception{
        boolean sr17=Boolean.getBoolean("sr17.browser");
        Path log=Path.of(sr17?"target/sr17-real-browser/process.log":"target/priority3-real-browser/process.log");Files.createDirectories(log.getParent());
        var process=new ProcessBuilder("node",Path.of(sr17?"../frontend/scripts/sr17-real.visual.mjs":"../frontend/scripts/priority3-real.visual.mjs").toAbsolutePath().normalize().toString(),origin).redirectErrorStream(true).redirectOutput(log.toFile());
        process.environment().put("PRIORITY3_DISPOSABLE_DATABASE",DATABASE);process.environment().put("PRIORITY3_TEST_TOKEN",token);
        var child=process.start();boolean done=child.waitFor(sr17?300:150,java.util.concurrent.TimeUnit.SECONDS);if(!done){child.descendants().forEach(ProcessHandle::destroyForcibly);child.destroyForcibly();}assertThat(done).isTrue();assertThat(child.exitValue()).as(Files.readString(log)).isZero();
    }
}
