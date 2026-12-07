package com.edu.unicauca.gasstation.backend.sales.application;

import com.edu.unicauca.gasstation.backend.sales.domain.models.HistoricalMigrationError;
import com.edu.unicauca.gasstation.backend.sales.domain.models.HistoricalMigrationReport;
import com.edu.unicauca.gasstation.backend.sales.domain.models.HistoricalMigrationRow;
import com.edu.unicauca.gasstation.backend.sales.domain.models.HistoricalMigrationWorker;
import com.edu.unicauca.gasstation.backend.sales.domain.repositories.HistoricalMigrationPort;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.migration.HistoricalMigrationParser;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Validates the whole historical file first and only then writes it. Any invalid row rejects the entire batch, and
 * already existing rows are reported as skipped instead of being updated.
 *
 * @author javiersolanop777
 */
@Service
@RequiredArgsConstructor
public class HistoricalMigrationService {

    private static final Set<String> ALLOWED_ROLES = Set.of("TITULAR", "APOYO");

    private final HistoricalMigrationParser atrParser;
    private final HistoricalMigrationPort atrPort;

    @Transactional
    public HistoricalMigrationReport importFile(String prmFileName, byte[] prmContent) {
        HistoricalMigrationParser.ParseResult objParsed = atrParser.parse(prmFileName, prmContent);
        List<HistoricalMigrationError> objErrors = new ArrayList<>(objParsed.atrErrors());
        Map<Integer, HistoricalMigrationWorker> objWorkerByLine = new HashMap<>();
        Map<LocalDate, Long> objConsecutiveByDate = new LinkedHashMap<>();
        Map<LocalDate, BigDecimal> objPointsByDate = new LinkedHashMap<>();
        Set<LocalDate> objCheckedDates = new HashSet<>();

        for (HistoricalMigrationRow objRow : objParsed.atrRows()) {
            Long objFileConsecutive = objConsecutiveByDate.putIfAbsent(objRow.atrDate(), objRow.atrConsecutive());
            if (objFileConsecutive != null && objFileConsecutive != objRow.atrConsecutive()) {
                objErrors.add(new HistoricalMigrationError(objRow.atrLineNumber(), "consecutivo",
                        "La fecha " + objRow.atrDate() + " ya tiene el consecutivo " + objFileConsecutive
                                + " en el archivo"));
            }

            if (objCheckedDates.add(objRow.atrDate())) {
                validateJournalIdentity(objRow, objErrors);
            }

            Optional<HistoricalMigrationWorker> objWorker = atrPort.findWorkerByDocument(objRow.atrVendorDocument());
            if (objWorker.isEmpty()) {
                objErrors.add(new HistoricalMigrationError(objRow.atrLineNumber(), "documento_vendedor",
                        "No existe un vendedor con el documento " + objRow.atrVendorDocument()));
            } else if (!ALLOWED_ROLES.contains(objWorker.get().atrRoleName())) {
                objErrors.add(new HistoricalMigrationError(objRow.atrLineNumber(), "documento_vendedor",
                        "El vendedor " + objRow.atrVendorDocument() + " no tiene un rol TITULAR o APOYO"));
            } else {
                objWorkerByLine.put(objRow.atrLineNumber(), objWorker.get());
            }

            if (objRow.atrPointsColombia() != null) {
                BigDecimal objPreviousPoints = objPointsByDate.putIfAbsent(objRow.atrDate(), objRow.atrPointsColombia());
                if (objPreviousPoints != null && objPreviousPoints.compareTo(objRow.atrPointsColombia()) != 0) {
                    objErrors.add(new HistoricalMigrationError(objRow.atrLineNumber(), "puntos_colombia",
                            "Los puntos de Colombia deben ser iguales en todas las filas de la fecha "
                                    + objRow.atrDate()));
                }
            }
        }

        if (objParsed.atrTotalRows() == 0 && objErrors.isEmpty()) {
            objErrors.add(new HistoricalMigrationError(2, "archivo", "El archivo no contiene filas de datos"));
        }

        if (!objErrors.isEmpty()) {
            HistoricalMigrationReport objRejected = HistoricalMigrationReport.rejected(
                    objParsed.atrTotalRows(), objErrors);
            atrPort.recordBatch(prmFileName, objRejected);
            return objRejected;
        }

        Map<LocalDate, List<HistoricalMigrationRow>> objRowsByDate = new LinkedHashMap<>();
        for (HistoricalMigrationRow objRow : objParsed.atrRows()) {
            objRowsByDate.computeIfAbsent(objRow.atrDate(), prmDate -> new ArrayList<>()).add(objRow);
        }

        int objImportedRows = 0;
        int objSkippedRows = 0;
        for (Map.Entry<LocalDate, List<HistoricalMigrationRow>> objEntry : objRowsByDate.entrySet()) {
            LocalDate objDate = objEntry.getKey();
            List<HistoricalMigrationRow> objRows = objEntry.getValue();
            HistoricalMigrationRow objFirst = objRows.getFirst();
            long objJournalId = atrPort.upsertJournal(objDate, objFirst.atrConsecutive(), objDate.atTime(6, 0));
            atrPort.ensureJournalSteps(objJournalId, objDate);
            atrPort.upsertStatisticsJournal(objDate, objJournalId, objFirst.atrConsecutive(), objRows.size());
            for (HistoricalMigrationRow objRow : objRows) {
                HistoricalMigrationWorker objWorker = objWorkerByLine.get(objRow.atrLineNumber());
                if (atrPort.insertVendorClose(objRow)) {
                    objImportedRows++;
                } else {
                    objSkippedRows++;
                }
                if (objRow.hasCardAmounts()) {
                    atrPort.upsertCredibanco(objRow, objWorker);
                }
                atrPort.upsertStatisticsShift(objRow, objWorker);
            }
            BigDecimal objPoints = objPointsByDate.get(objDate);
            if (objPoints != null) {
                atrPort.upsertPointsColombia(objDate, objPoints);
            }
        }

        HistoricalMigrationReport objImported = HistoricalMigrationReport.imported(
                objParsed.atrTotalRows(), objImportedRows, objSkippedRows);
        atrPort.recordBatch(prmFileName, objImported);
        return objImported;
    }

    private void validateJournalIdentity(HistoricalMigrationRow prmRow, List<HistoricalMigrationError> prmErrors) {
        Optional<Long> objStoredConsecutive = atrPort.findJournalConsecutive(prmRow.atrDate());
        if (objStoredConsecutive.isPresent()) {
            if (objStoredConsecutive.get() != prmRow.atrConsecutive()) {
                prmErrors.add(new HistoricalMigrationError(prmRow.atrLineNumber(), "consecutivo",
                        "La fecha " + prmRow.atrDate() + " ya existe con el consecutivo "
                                + objStoredConsecutive.get()));
            }
            return;
        }
        Optional<LocalDate> objDateByConsecutive = atrPort.findJournalDateByConsecutive(prmRow.atrConsecutive());
        if (objDateByConsecutive.isPresent()) {
            prmErrors.add(new HistoricalMigrationError(prmRow.atrLineNumber(), "consecutivo",
                    "El consecutivo " + prmRow.atrConsecutive() + " ya pertenece a la fecha "
                            + objDateByConsecutive.get()));
        }
    }
}
