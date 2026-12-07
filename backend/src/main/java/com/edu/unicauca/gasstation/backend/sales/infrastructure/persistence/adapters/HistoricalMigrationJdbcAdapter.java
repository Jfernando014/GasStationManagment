package com.edu.unicauca.gasstation.backend.sales.infrastructure.persistence.adapters;

import com.edu.unicauca.gasstation.backend.sales.domain.models.HistoricalMigrationError;
import com.edu.unicauca.gasstation.backend.sales.domain.models.HistoricalMigrationReport;
import com.edu.unicauca.gasstation.backend.sales.domain.models.HistoricalMigrationRow;
import com.edu.unicauca.gasstation.backend.sales.domain.models.HistoricalMigrationWorker;
import com.edu.unicauca.gasstation.backend.sales.domain.repositories.HistoricalMigrationPort;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * PostgreSQL adapter of the historical migration. Every insert uses ON CONFLICT DO NOTHING so the seed and any
 * previously imported row are never modified or removed.
 *
 * @author javiersolanop777
 */
@Repository
@RequiredArgsConstructor
public class HistoricalMigrationJdbcAdapter implements HistoricalMigrationPort {

    private static final List<String> STEP_NAMES = List.of(
            "Personal del día", "Cierre por vendedor", "Medios electrónicos", "Consolidado y caja",
            "Medición y existencias", "Cierre de jornada");
    private static final List<int[]> STEP_TIMES = List.of(
            new int[]{20, 5}, new int[]{20, 10}, new int[]{20, 15}, new int[]{20, 20}, new int[]{20, 25},
            new int[]{21, 30});

    private final JdbcTemplate atrJdbc;

    @Override
    public Optional<HistoricalMigrationWorker> findWorkerByDocument(String prmDocument) {
        List<HistoricalMigrationWorker> objWorkers = atrJdbc.query("""
                SELECT w.id, r.name AS role_name
                FROM worker w
                LEFT JOIN role r ON r.id = w.role_id
                WHERE w.document = ?
                """, (prmResult, prmIndex) -> new HistoricalMigrationWorker(
                        prmResult.getObject("id", UUID.class), prmResult.getString("role_name")), prmDocument);
        return objWorkers.stream().findFirst();
    }

    @Override
    public Optional<Long> findJournalConsecutive(LocalDate prmDate) {
        List<Long> objValues = atrJdbc.query(
                "SELECT consecutive FROM journals WHERE journal_date = ?",
                (prmResult, prmIndex) -> prmResult.getLong("consecutive"), Date.valueOf(prmDate));
        return objValues.stream().findFirst();
    }

    @Override
    public Optional<LocalDate> findJournalDateByConsecutive(long prmConsecutive) {
        List<LocalDate> objValues = atrJdbc.query(
                "SELECT journal_date FROM journals WHERE consecutive = ?",
                (prmResult, prmIndex) -> prmResult.getDate("journal_date").toLocalDate(), prmConsecutive);
        return objValues.stream().findFirst();
    }

    @Override
    public long upsertJournal(LocalDate prmDate, long prmConsecutive, LocalDateTime prmCreatedAt) {
        atrJdbc.update("""
                INSERT INTO journals (journal_date, consecutive, status, created_at)
                VALUES (?, ?, 'CLOSED', ?)
                ON CONFLICT (journal_date) DO NOTHING
                """, Date.valueOf(prmDate), prmConsecutive, Timestamp.valueOf(prmCreatedAt));
        Long objId = atrJdbc.queryForObject(
                "SELECT id FROM journals WHERE journal_date = ?", Long.class, Date.valueOf(prmDate));
        return objId == null ? 0L : objId;
    }

    @Override
    public void ensureJournalSteps(long prmJournalId, LocalDate prmDate) {
        for (int i = 0; i < STEP_NAMES.size(); i++) {
            int[] objTime = STEP_TIMES.get(i);
            LocalDateTime objCompletedAt = prmDate.atTime(objTime[0], objTime[1]);
            atrJdbc.update("""
                    INSERT INTO journal_steps (journal_id, step_number, name, status, completed_at)
                    VALUES (?, ?, ?, 'COMPLETED', ?)
                    ON CONFLICT (journal_id, step_number) DO NOTHING
                    """, prmJournalId, i + 1, STEP_NAMES.get(i), Timestamp.valueOf(objCompletedAt));
        }
    }

    @Override
    public boolean insertVendorClose(HistoricalMigrationRow prmRow) {
        int objInserted = atrJdbc.update("""
                INSERT INTO vendor_shift_closes (
                    journal_date, vendor_document, vendor_name, shift_name, pump_number, cash, ga, credibanco, qr,
                    redemptions, total_delivered, gallons_motor, gallons_diesel, gallons_extra, gallons_maxpro,
                    basket_dominus_amount, dominus_tirilla, real_discrepancy, applied_tolerance, result_status,
                    created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?)
                ON CONFLICT (journal_date, vendor_document, shift_name) DO NOTHING
                """,
                Date.valueOf(prmRow.atrDate()), prmRow.atrVendorDocument(), prmRow.atrVendorName(),
                prmRow.atrShiftName(), prmRow.atrPumpNumber(), prmRow.atrCash(), prmRow.atrGa(),
                prmRow.atrCredibanco(), prmRow.atrQr(), prmRow.atrRedemptions(), prmRow.atrTotalDelivered(),
                prmRow.atrGallonsMotor(), prmRow.atrGallonsDiesel(), prmRow.atrGallonsExtra(),
                prmRow.atrGallonsMaxpro(), prmRow.atrBasketDominusAmount(), prmRow.atrDominusTirilla(),
                prmRow.atrRealDiscrepancy(), prmRow.atrResultStatus(),
                Timestamp.valueOf(prmRow.atrDate().atTime(21, 0)), Timestamp.valueOf(prmRow.atrDate().atTime(21, 5)));
        return objInserted > 0;
    }

    @Override
    public void upsertCredibanco(HistoricalMigrationRow prmRow, HistoricalMigrationWorker prmWorker) {
        atrJdbc.update("""
                INSERT INTO credibanco_vendor_day (
                    business_date, worker_id, shift_code, mastercard, visa, amex, mastercard_dawn, visa_dawn,
                    amex_dawn, planilla_credibanco, planilla_qr, planilla_redemptions, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 0, 0, 0, ?, ?, ?, ?)
                ON CONFLICT (business_date, worker_id) DO NOTHING
                """,
                Date.valueOf(prmRow.atrDate()), prmWorker.atrId(), prmRow.atrShiftName(),
                zeroIfNull(prmRow.atrMastercard()), zeroIfNull(prmRow.atrVisa()), zeroIfNull(prmRow.atrAmex()),
                prmRow.atrCredibanco(), prmRow.atrQr(), prmRow.atrRedemptions(),
                Timestamp.valueOf(prmRow.atrDate().atTime(21, 5)));
    }

    @Override
    public void upsertPointsColombia(LocalDate prmDate, BigDecimal prmPoints) {
        atrJdbc.update("""
                INSERT INTO points_colombia_day (business_date, points_total, source, updated_at)
                VALUES (?, ?, 'EXCEL', ?)
                ON CONFLICT (business_date) DO NOTHING
                """, Date.valueOf(prmDate), prmPoints, Timestamp.valueOf(prmDate.atTime(21, 5)));
    }

    @Override
    public void upsertStatisticsJournal(LocalDate prmDate, long prmJournalId, long prmConsecutive, int prmSaleCount) {
        LocalDateTime objClosedAt = prmDate.atTime(21, 0);
        atrJdbc.update("""
                INSERT INTO statistics_journal_sales (
                    journal_date, journal_id, consecutive, closed_at, closed_at_nano, status, attempts, sale_count,
                    processed_at, updated_at)
                VALUES (?, ?, ?, ?, 0, 'PROCESSED', 1, ?, ?, ?)
                ON CONFLICT (journal_date) DO NOTHING
                """, Date.valueOf(prmDate), prmJournalId, prmConsecutive, Timestamp.valueOf(objClosedAt), prmSaleCount,
                Timestamp.valueOf(objClosedAt), Timestamp.valueOf(objClosedAt));
    }

    @Override
    public void upsertStatisticsShift(HistoricalMigrationRow prmRow, HistoricalMigrationWorker prmWorker) {
        boolean objSupport = "APOYO".equals(prmWorker.atrRoleName());
        atrJdbc.update("""
                INSERT INTO statistics_shift_sale (
                    journal_date, vendor_document, shift_name, worker_id, vendor_name, worked_code, effective_role,
                    support, motor_gallons, motor_gallons_scale, diesel_gallons, diesel_gallons_scale, extra_gallons,
                    extra_gallons_scale, maxpro_gallons, maxpro_gallons_scale, basket_dominus_amount_cop,
                    basket_dominus_amount_cop_scale, dominus_tirilla_cop, dominus_tirilla_cop_scale, total_delivered_cop,
                    total_delivered_cop_scale)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (journal_date, vendor_document, shift_name) DO NOTHING
                """,
                Date.valueOf(prmRow.atrDate()), prmRow.atrVendorDocument(), prmRow.atrShiftName(), prmWorker.atrId(),
                prmRow.atrVendorName(), prmRow.atrShiftName(), prmWorker.atrRoleName(), objSupport,
                prmRow.atrGallonsMotor(), prmRow.atrGallonsMotor().scale(),
                prmRow.atrGallonsDiesel(), prmRow.atrGallonsDiesel().scale(),
                prmRow.atrGallonsExtra(), prmRow.atrGallonsExtra().scale(),
                prmRow.atrGallonsMaxpro(), prmRow.atrGallonsMaxpro().scale(),
                prmRow.atrBasketDominusAmount(), prmRow.atrBasketDominusAmount().scale(),
                prmRow.atrDominusTirilla(), prmRow.atrDominusTirilla().scale(),
                prmRow.atrTotalDelivered(), prmRow.atrTotalDelivered().scale());
    }

    @Override
    public void recordBatch(String prmFileName, HistoricalMigrationReport prmReport) {
        Long objBatchId = atrJdbc.queryForObject("""
                INSERT INTO historical_migration_batch (
                    file_name, status, total_rows, imported_rows, skipped_rows, rejected_rows)
                VALUES (?, ?, ?, ?, ?, ?)
                RETURNING id
                """, Long.class,
                truncate(prmFileName, 255), prmReport.atrStatus(), prmReport.atrTotalRows(),
                prmReport.atrImportedRows(), prmReport.atrSkippedRows(), prmReport.atrRejectedRows());
        if (objBatchId == null) {
            return;
        }
        for (HistoricalMigrationError objError : prmReport.atrErrors()) {
            atrJdbc.update("""
                    INSERT INTO historical_migration_error (batch_id, line_number, field, message)
                    VALUES (?, ?, ?, ?)
                    """, objBatchId, objError.atrLineNumber(), truncate(objError.atrField(), 60),
                    truncate(objError.atrMessage(), 500));
        }
    }

    private static BigDecimal zeroIfNull(BigDecimal prmValue) {
        return prmValue == null ? BigDecimal.ZERO : prmValue;
    }

    private static String truncate(String prmValue, int prmMaxLength) {
        if (prmValue == null || prmValue.isBlank()) {
            return "archivo";
        }
        return prmValue.length() <= prmMaxLength ? prmValue : prmValue.substring(0, prmMaxLength);
    }
}
