package com.edu.unicauca.gasstation.backend.sales.domain.repositories;

import com.edu.unicauca.gasstation.backend.sales.domain.models.HistoricalMigrationReport;
import com.edu.unicauca.gasstation.backend.sales.domain.models.HistoricalMigrationRow;
import com.edu.unicauca.gasstation.backend.sales.domain.models.HistoricalMigrationWorker;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Persistence port used by the historical migration. Every insert keeps existing rows untouched.
 *
 * @author javiersolanop777
 */
public interface HistoricalMigrationPort {

    Optional<HistoricalMigrationWorker> findWorkerByDocument(String prmDocument);

    Optional<Long> findJournalConsecutive(LocalDate prmDate);

    Optional<LocalDate> findJournalDateByConsecutive(long prmConsecutive);

    long upsertJournal(LocalDate prmDate, long prmConsecutive, LocalDateTime prmCreatedAt);

    void ensureJournalSteps(long prmJournalId, LocalDate prmDate);

    boolean insertVendorClose(HistoricalMigrationRow prmRow);

    void upsertCredibanco(HistoricalMigrationRow prmRow, HistoricalMigrationWorker prmWorker);

    void upsertPointsColombia(LocalDate prmDate, BigDecimal prmPoints);

    void upsertStatisticsJournal(LocalDate prmDate, long prmJournalId, long prmConsecutive, int prmSaleCount);

    void upsertStatisticsShift(HistoricalMigrationRow prmRow, HistoricalMigrationWorker prmWorker);

    void recordBatch(String prmFileName, HistoricalMigrationReport prmReport);
}
