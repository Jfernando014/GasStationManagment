package com.edu.unicauca.gasstation.backend.workers.infrastructure.sales;

import com.edu.unicauca.gasstation.backend.sales.WorkedShiftsReadPort;
import com.edu.unicauca.gasstation.backend.workers.domain.models.SyncStatus;
import com.edu.unicauca.gasstation.backend.workers.domain.repositories.HoursSyncRepository;
import com.edu.unicauca.gasstation.backend.workers.domain.repositories.WorkerDayHoursRepository;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Uses Workers' closed-day hours, including zero-sales shifts and excluding absent/non-selling staff. */
@Component
@Transactional(readOnly = true)
public class VerifiedWorkedShiftsAdapter implements WorkedShiftsReadPort {
    private final WorkerDayHoursRepository hours;
    private final HoursSyncRepository sync;
    public VerifiedWorkedShiftsAdapter(WorkerDayHoursRepository hours, HoursSyncRepository sync) { this.hours = hours; this.sync = sync; }
    @Override public Snapshot read(LocalDate from, LocalDate to) {
        if (to.isBefore(from) || ChronoUnit.DAYS.between(from, to) >= 3660) throw new IllegalArgumentException("Invalid attendance range");
        var states = sync.findBetween(from, to).stream().collect(Collectors.toMap(row -> row.workDate(), Function.identity()));
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            var state = states.get(date);
            if (state == null || state.status() != SyncStatus.PROCESSED || !state.noveltiesApplied() || state.closedAt() == null)
                return new Snapshot(false, List.of(), "CLOSED_WORKED_SHIFTS_INCOMPLETE");
        }
        var records = hours.findBetween(from, to);
        if (records.stream().anyMatch(row -> !row.noveltiesApplied()))
            return new Snapshot(false, List.of(), "WORKED_SHIFTS_NOVELTIES_NOT_CONFIRMED");
        return new Snapshot(true, records.stream().filter(row -> !row.absent() && row.totalHours() > 0
                && ("TITULAR".equals(row.dayRole()) || "APOYO".equals(row.dayRole())))
                .map(row -> new WorkedShift(row.workDate() + "/" + row.workerId() + "/" + row.workedCode(),
                        row.workerId(), row.workDate())).toList());
    }
}
