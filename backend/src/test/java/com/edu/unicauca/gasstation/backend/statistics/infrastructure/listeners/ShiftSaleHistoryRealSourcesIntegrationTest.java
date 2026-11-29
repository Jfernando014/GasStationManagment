package com.edu.unicauca.gasstation.backend.statistics.infrastructure.listeners;

import com.edu.unicauca.gasstation.backend.sales.SellerCloseQuery;
import com.edu.unicauca.gasstation.backend.sales.api.VendorShiftCloseController;
import com.edu.unicauca.gasstation.backend.sales.api.dto.VendorShiftCloseBatchRequestDto;
import com.edu.unicauca.gasstation.backend.sales.api.dto.VendorShiftCloseBatchRequestDto.VendorShiftCloseItemRequestDto;
import com.edu.unicauca.gasstation.backend.sales.application.SellerCloseQueryServiceImpl;
import com.edu.unicauca.gasstation.backend.sales.domain.JournalRepository;
import com.edu.unicauca.gasstation.backend.sales.domain.JournalStatus;
import com.edu.unicauca.gasstation.backend.sales.domain.repositories.DayStaffReadPort.AssignedVendor;
import com.edu.unicauca.gasstation.backend.sales.domain.services.DiscrepancyToleranceService;
import com.edu.unicauca.gasstation.backend.sales.domain.services.JournalService;
import com.edu.unicauca.gasstation.backend.sales.domain.services.VendorCloseCalculationEngine;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.persistence.adapters.DayJournalAdapter;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.persistence.adapters.DayStaffReadPortAdapter;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.persistence.adapters.DiscrepancyToleranceRepositoryAdapter;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.persistence.adapters.FuelPriceReadPortAdapter;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.persistence.adapters.VendorShiftCloseRepositoryAdapter;
import com.edu.unicauca.gasstation.backend.shifts.daystaff.DayStaff;
import com.edu.unicauca.gasstation.backend.shifts.daystaff.DayStaffQuery;
import com.edu.unicauca.gasstation.backend.shifts.domain.services.DayStaffQueryService;
import com.edu.unicauca.gasstation.backend.shifts.infrastructure.persistence.adapters.ShiftAssignmentRepositoryImpl;
import com.edu.unicauca.gasstation.backend.shifts.infrastructure.persistence.adapters.ShiftNoveltyRepositoryImpl;
import com.edu.unicauca.gasstation.backend.shifts.infrastructure.persistence.mappers.ShiftCodePersistenceMapper;
import com.edu.unicauca.gasstation.backend.shifts.spi.DayJournalPort;
import com.edu.unicauca.gasstation.backend.statistics.application.ShiftSaleHistoryRecoveryService;
import com.edu.unicauca.gasstation.backend.statistics.application.ShiftSaleHistoryRegistrationService;
import com.edu.unicauca.gasstation.backend.statistics.domain.models.JournalSalesProcessing;
import com.edu.unicauca.gasstation.backend.statistics.domain.models.ShiftSaleHistoryRange;
import com.edu.unicauca.gasstation.backend.statistics.domain.repositories.ShiftSaleHistoryRepository;
import com.edu.unicauca.gasstation.backend.statistics.infrastructure.persistence.adapters.ShiftSaleHistoryRepositoryAdapter;
import com.edu.unicauca.gasstation.backend.workers.infrastructure.persistence.adapters.WorkerRepositoryImpl;
import com.edu.unicauca.gasstation.backend.workers.infrastructure.persistence.mappers.WorkerPersistenceMapper;
import com.edu.unicauca.gasstation.backend.workers.infrastructure.shifts.WorkerScheduleDirectory;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static com.edu.unicauca.gasstation.backend.statistics.domain.models.JournalSalesProcessing.Status.PENDING;
import static com.edu.unicauca.gasstation.backend.statistics.domain.models.JournalSalesProcessing.Status.PROCESSED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

/**
 * SCRUM-107: real Sales, Workers and Shifts producers, using the production migrations unchanged.
 * Production classes are imported only to assemble the test; Statistics still consumes public query contracts.
 * The Sales controller is called directly, so these are integration tests, not HTTP/security acceptance tests.
 *
 * V40 allows the unmodified Worker UUID to travel through the real Sales writer and journal event to history.
 * Legacy documents remain verbatim and unresolved, without inventing a document-to-UUID business rule.
 * Missing submissions remain pending; explicit zero-sale submissions are valid recorded sales.
 *
 * All connections and migrations use the non-reusable PostgreSQLContainer URL below, never application
 * datasource configuration. No full application/component scan, production datasource or recovery scheduler
 * is started. Fixtures and cleanup affect only this disposable database.
 */
@Testcontainers
class ShiftSaleHistoryRealSourcesIntegrationTest {
    private static final String ROOT = "com.edu.unicauca.gasstation.backend";
    private static final String DATABASE = "scrum107_identity_2a";
    private static final LocalDate DATE = LocalDate.of(2026, 11, 10);
    private static final UUID WORKER_A = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID WORKER_B = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final String DOCUMENT_A = "001001";
    private static final String DOCUMENT_B = "002002";

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new com.edu.unicauca.gasstation.backend.statistics.IsolatedPostgresContainer("postgres:16-alpine")
            .withDatabaseName(DATABASE).withReuse(false);

    private static AnnotationConfigApplicationContext context;
    private static JdbcTemplate jdbc;
    private static VendorShiftCloseController closes;
    private static SellerCloseQuery sales;
    private static DayStaffQuery staff;
    private static JournalService journals;
    private static ShiftSaleHistoryRepository history;
    private static ShiftSaleHistoryRecoveryService recovery;
    private long journalId;

    @TestConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan({ROOT + ".sales.domain", ROOT + ".sales.infrastructure.persistence.entities",
            ROOT + ".shifts.infrastructure.persistence.entities", ROOT + ".workers.infrastructure.persistence.entities",
            "org.springframework.modulith.events.jpa"})
    @EnableJpaRepositories(basePackages = {ROOT + ".sales.domain", ROOT + ".sales.infrastructure.persistence.repositories",
            ROOT + ".shifts.infrastructure.persistence.repositories", ROOT + ".workers.infrastructure.persistence.repositories"})
    @Import({VendorShiftCloseController.class, SellerCloseQueryServiceImpl.class,
            VendorShiftCloseRepositoryAdapter.class, VendorCloseCalculationEngine.class,
            DiscrepancyToleranceService.class, DiscrepancyToleranceRepositoryAdapter.class,
            DayStaffReadPortAdapter.class, FuelPriceReadPortAdapter.class, JournalService.class, DayJournalAdapter.class,
            DayStaffQueryService.class, ShiftAssignmentRepositoryImpl.class, ShiftNoveltyRepositoryImpl.class,
            ShiftCodePersistenceMapper.class, WorkerScheduleDirectory.class, WorkerRepositoryImpl.class,
            WorkerPersistenceMapper.class, JournalClosedShiftSalesListener.class, JournalClosingSalesGuard.class,
            ShiftSaleHistoryRegistrationService.class, ShiftSaleHistoryRepositoryAdapter.class,
            ShiftSaleHistoryRecoveryService.class})
    static class RealSourcesApplication {
    }

    @BeforeAll
    static void startOnlyTheDisposableApplicationContext() {
        context = new AnnotationConfigApplicationContext();
        TestPropertyValues.of(
                "spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                "spring.datasource.username=" + POSTGRES.getUsername(),
                "spring.datasource.password=" + POSTGRES.getPassword(),
                "spring.datasource.hikari.maximum-pool-size=6",
                "spring.datasource.hikari.connection-init-sql=SET lock_timeout = '10s'",
                "spring.jpa.hibernate.ddl-auto=validate",
                "spring.jpa.open-in-view=false",
                "spring.modulith.republish-outstanding-events-on-restart=false",
                "statistics.shift-sales.recovery.enabled=false"
        ).applyTo(context);
        context.register(RealSourcesApplication.class);
        context.refresh();
        jdbc = context.getBean(JdbcTemplate.class);
        assertThat(jdbc.queryForObject("SELECT current_database()", String.class)).isEqualTo(DATABASE);
        closes = context.getBean(VendorShiftCloseController.class);
        sales = context.getBean(SellerCloseQuery.class);
        staff = context.getBean(DayStaffQuery.class);
        journals = context.getBean(JournalService.class);
        history = context.getBean(ShiftSaleHistoryRepository.class);
        recovery = context.getBean(ShiftSaleHistoryRecoveryService.class);
        assertThat(AopUtils.getTargetClass(sales)).isEqualTo(SellerCloseQueryServiceImpl.class);
        assertThat(AopUtils.getTargetClass(staff)).isEqualTo(DayStaffQueryService.class);
    }

    @AfterAll
    static void stopOnlyThisApplicationContext() {
        if (context != null) context.close();
    }

    @BeforeEach
    void seedRealWorkersAssignmentsAndConfirmedStepOneOnlyInTheContainer() {
        assertThat(jdbc.queryForObject("SELECT current_database()", String.class)).isEqualTo(DATABASE);
        jdbc.execute("TRUNCATE statistics_shift_sale, statistics_journal_sales, event_publication, "
                + "vendor_shift_closes, journals, shift_novelty, shift_assignment, worker, shift_code, role "
                + "RESTART IDENTITY CASCADE");
        UUID titular = UUID.fromString("10000000-0000-4000-8000-000000000001");
        UUID support = UUID.fromString("10000000-0000-4000-8000-000000000002");
        UUID day = UUID.fromString("20000000-0000-4000-8000-000000000001");
        UUID afternoon = UUID.fromString("20000000-0000-4000-8000-000000000002");
        jdbc.update("INSERT INTO role (id, name, dispenser) VALUES (?, 'TITULAR', 1), (?, 'APOYO', 3)", titular, support);
        jdbc.update("INSERT INTO shift_code (id, code, name, role_id, period, start_hour_1, end_hour_1) "
                + "VALUES (?, 'DIA', 'Day', ?, 'DAY', 6, 18), (?, '12-7', 'Support', ?, 'DAY', 12, 19)",
                day, titular, afternoon, support);
        jdbc.update("INSERT INTO worker (id, full_name, document, role_id) VALUES (?, ?, ?, ?), (?, ?, ?, ?)",
                WORKER_A, "Seller A", DOCUMENT_A, titular, WORKER_B, "Seller B", DOCUMENT_B, support);
        jdbc.update("INSERT INTO shift_assignment (worker_id, work_date, shift_code_id) VALUES (?, ?, ?), (?, ?, ?)",
                WORKER_A, DATE, day, WORKER_B, DATE, afternoon);
        journalId = journals.getOrCreateJournal(DATE).getId();
        context.getBean(DayJournalPort.class).markStep1Completed(DATE);
        DayStaff realStaff = staff.getDayStaff(DATE);
        assertThat(realStaff.step1Status()).isEqualTo(DayStaff.Step1Status.CONFIRMED);
        assertThat(realStaff.noveltiesApplied()).isTrue();
        assertThat(realStaff.members()).extracting(DayStaff.Member::workerId).containsExactly(WORKER_A, WORKER_B);
    }

    @Test
    @DisplayName("Real assigned Worker UUID persists through Sales, committed journal event and Statistics history")
    void realAssignedWorkerUuidProducesAnImmutableHistoricalSnapshot() {
        AssignedVendor assigned = assigned(WORKER_A);
        assertThat(assigned.document()).isEqualTo(WORKER_A.toString()).hasSize(36).isNotEqualTo(DOCUMENT_A);
        assertThat(jdbc.queryForList("SELECT character_maximum_length FROM information_schema.columns "
                + "WHERE table_schema = current_schema() AND column_name = 'vendor_document' "
                + "AND table_name IN ('vendor_shift_closes', 'incentive_additive_sale')", Integer.class))
                .containsExactlyInAnyOrder(64, 64);

        closes.registerVendorCloses(DATE, new VendorShiftCloseBatchRequestDto(DATE, List.of(item(assigned.document(), assigned))));
        assertThat(sales.findVendorClosesByDate(DATE)).singleElement()
                .extracting(SellerCloseQuery.VendorCloseSummary::vendorDocument).isEqualTo(WORKER_A.toString());
        journals.closeJournal(journalId);

        assertThat(history.findProcessing(DATE).orElseThrow().status()).isEqualTo(PROCESSED);
        var snapshots = history.findByDate(DATE);
        assertThat(snapshots).singleElement().satisfies(snapshot -> {
            assertThat(snapshot.workerId()).isEqualTo(WORKER_A);
            assertThat(snapshot.identity().vendorDocument()).isEqualTo(WORKER_A.toString());
            assertThat(snapshot.workedCode()).isEqualTo(assigned.shiftName());
            assertThat(snapshot.sales().motorGallons()).isEqualByComparingTo("12.345");
        });
        assertThat(history.readRange(DATE, DATE).complete()).isTrue();
        assertThat(incompletePublications()).isZero();
        jdbc.update("UPDATE worker SET full_name = 'Renamed after closing' WHERE id = ?", WORKER_A);
        recovery.recoverPending();
        context.getBean(ShiftSaleHistoryRegistrationService.class)
                .registerClosedJournal(history.findProcessing(DATE).orElseThrow().journal());
        assertThat(history.findByDate(DATE)).isEqualTo(snapshots);
    }

    @Test
    @DisplayName("DEPENDENCY BLOCK: an unknown legacy document remains pending without a registered identity")
    void unknownLegacyDocumentIsNotGuessedIntoAWorkerAndRecoveryDoesNotFabricateHistory() {
        AssignedVendor assigned = assigned(WORKER_A);
        closes.registerVendorCloses(DATE, new VendorShiftCloseBatchRequestDto(DATE, List.of(item("UNKNOWN-LEGACY", assigned))));
        assertThat(sales.findVendorClosesByDate(DATE)).singleElement().satisfies(close -> {
            assertThat(close.vendorDocument()).isEqualTo("UNKNOWN-LEGACY");
            assertThat(close.gallonsMotor()).isEqualByComparingTo("12.345");
        });

        journals.closeJournal(journalId);

        JournalSalesProcessing first = assertPending("INVALID_VENDOR_IDENTIFIER", 1);
        assertThat(incompletePublications()).isEqualTo(1);
        recovery.recoverPending();
        assertThat(assertPending("INVALID_VENDOR_IDENTIFIER", 2).journal()).isEqualTo(first.journal());
        assertThat(sales.findVendorClosesByDate(DATE)).singleElement()
                .extracting(SellerCloseQuery.VendorCloseSummary::vendorDocument).isEqualTo("UNKNOWN-LEGACY");
        assertThat(incompletePublications()).isEqualTo(1);
    }

    @Test
    void aRegisteredDocumentResolvesThroughThePublicWorkerDirectoryWithoutRewritingSourceIdentity() {
        var assigned = assigned(WORKER_A);
        closes.registerVendorCloses(DATE, new VendorShiftCloseBatchRequestDto(DATE, List.of(item(DOCUMENT_A, assigned))));
        journals.closeJournal(journalId);
        assertThat(history.findProcessing(DATE).orElseThrow().status()).isEqualTo(PROCESSED);
        assertThat(history.findByDate(DATE)).singleElement().satisfies(row -> {
            assertThat(row.workerId()).isEqualTo(WORKER_A);
            assertThat(row.identity().vendorDocument()).isEqualTo(DOCUMENT_A);
        });
        assertThat(incompletePublications()).isZero();
    }

    @Test
    @DisplayName("A real UUID batch persists titular and support and produces both historical snapshots")
    void realUuidBatchPersistsAndCertifiesBothEffectiveSellers() {
        AssignedVendor legacy = assigned(WORKER_B);
        AssignedVendor current = assigned(WORKER_A);

        closes.registerVendorCloses(DATE, new VendorShiftCloseBatchRequestDto(DATE,
                List.of(item(legacy.document(), legacy), item(current.document(), current))));
        assertThat(sales.findVendorClosesByDate(DATE)).hasSize(2);
        journals.closeJournal(journalId);

        assertThat(history.findProcessing(DATE).orElseThrow().saleCount()).isEqualTo(2);
        assertThat(history.findByDate(DATE)).hasSize(2)
                .anySatisfy(snapshot -> {
                    assertThat(snapshot.workerId()).isEqualTo(WORKER_B);
                    assertThat(snapshot.support()).isTrue();
                });
        assertThat(incompletePublications()).isZero();
    }

    @Test
    @DisplayName("Real unconfirmed staff cannot certify a persisted UUID close")
    void realStepOneStateIsRespectedBeforeAttemptingIdentityResolution() {
        AssignedVendor assigned = assigned(WORKER_A);
        closes.registerVendorCloses(DATE, new VendorShiftCloseBatchRequestDto(DATE, List.of(item(assigned.document(), assigned))));
        // A separate valid source state, not a replacement of the UUID to make a successful history test.
        jdbc.update("UPDATE journal_steps SET status = 'PENDING', completed_at = NULL "
                + "WHERE journal_id = ? AND step_number = 1", journalId);
        assertThat(staff.getDayStaff(DATE).step1Status()).isEqualTo(DayStaff.Step1Status.PENDING);

        journals.closeJournal(journalId);

        assertPending("STAFF_NOT_CONFIRMED", 1);
        assertThat(incompletePublications()).isEqualTo(1);
    }

    @Test
    @DisplayName("A rejected batch leaves the journal open for a successful corrected UUID retry")
    void closingAfterARejectedSubmissionIsPreventedAndTheSellerCanRetry() {
        AssignedVendor assigned = assigned(WORKER_A);
        // A genuine database failure after an earlier valid UUID row; no schema alteration or source mock.
        Throwable failure = catchThrowable(() -> closes.registerVendorCloses(DATE,
                new VendorShiftCloseBatchRequestDto(DATE, List.of(item(assigned.document(), assigned),
                        item("x".repeat(65), assigned(WORKER_B))))));
        assertThat(failure).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(sales.findVendorClosesByDate(DATE)).isEmpty();

        assertThat(catchThrowable(() -> journals.closeJournal(journalId)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("sin cierres guardados");
        assertThat(journals.getJournalById(journalId).getStatus()).isEqualTo(JournalStatus.OPEN);
        assertThat(history.findProcessing(DATE)).isEmpty();
        assertThat(incompletePublications()).isZero();

        closes.registerVendorCloses(DATE, new VendorShiftCloseBatchRequestDto(DATE, List.of(item(assigned.document(), assigned))));
        journals.closeJournal(journalId);

        assertThat(history.findProcessing(DATE).orElseThrow().status()).isEqualTo(PROCESSED);
        assertThat(history.findByDate(DATE)).hasSize(1);
    }

    @Test
    void anOlderClosedJournalWithMissingSubmissionsRemainsPendingInsteadOfCertifyingZeroSales() {
        // Simulate a journal committed by an older version, before the synchronous closing guard existed.
        jdbc.update("UPDATE journals SET status = 'CLOSED' WHERE id = ?", journalId);
        var journal = new com.edu.unicauca.gasstation.backend.statistics.domain.models.ClosedJournalSnapshot(
                journalId, DATE, journals.getJournalById(journalId).getConsecutive(), java.time.LocalDateTime.now());
        assertThat(catchThrowable(() -> context.getBean(ShiftSaleHistoryRegistrationService.class).registerClosedJournal(journal)))
                .isInstanceOf(com.edu.unicauca.gasstation.backend.statistics.exception.ShiftSaleHistoryIntegrationException.class);

        assertPending("MISSING_SELLER_CLOSES", 1);
        recovery.recoverPending();
        assertPending("MISSING_SELLER_CLOSES", 2);
    }

    @Test
    void anExplicitZeroSaleCloseIsRecordedInsteadOfBeingConfusedWithMissingData() {
        AssignedVendor assigned = assigned(WORKER_A);
        var zero = new VendorShiftCloseItemRequestDto(null, assigned.document(), assigned.name(), assigned.shiftName(),
                assigned.pumpNumber(), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, null, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, List.of());
        closes.registerVendorCloses(DATE, new VendorShiftCloseBatchRequestDto(DATE, List.of(zero)));

        journals.closeJournal(journalId);

        assertThat(history.findProcessing(DATE).orElseThrow().status()).isEqualTo(PROCESSED);
        assertThat(history.findProcessing(DATE).orElseThrow().saleCount()).isEqualTo(1);
        assertThat(history.findByDate(DATE)).singleElement()
                .satisfies(snapshot -> assertThat(snapshot.sales().motorGallons()).isZero());
    }

    private AssignedVendor assigned(UUID workerId) {
        return closes.getAssignedStaff(DATE).stream().filter(vendor -> vendor.document().equals(workerId.toString()))
                .findFirst().orElseThrow();
    }

    private static VendorShiftCloseItemRequestDto item(String originalIdentifier, AssignedVendor assigned) {
        return new VendorShiftCloseItemRequestDto(null, originalIdentifier, assigned.name(), assigned.shiftName(),
                assigned.pumpNumber(), new BigDecimal("100.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, null, new BigDecimal("12.345"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("25.00"), new BigDecimal("100.00"), List.of());
    }

    private static JournalSalesProcessing assertPending(String code, int attempts) {
        JournalSalesProcessing state = history.findProcessing(DATE).orElseThrow();
        assertThat(state.status()).isEqualTo(PENDING);
        assertThat(state.lastError()).contains(code);
        assertThat(state.attempts()).isEqualTo(attempts);
        assertThat(state.saleCount()).isNull();
        assertThat(history.findByDate(DATE)).isEmpty();
        assertThat(history.readRange(DATE, DATE).complete()).isFalse();
        assertThat(journals.getJournalById(state.journal().journalId()).getStatus()).isEqualTo(JournalStatus.CLOSED);
        return state;
    }

    private static int incompletePublications() {
        return jdbc.queryForObject("SELECT count(*) FROM event_publication WHERE listener_id = ? "
                + "AND completion_date IS NULL", Integer.class, JournalClosedShiftSalesListener.LISTENER_ID);
    }
}
