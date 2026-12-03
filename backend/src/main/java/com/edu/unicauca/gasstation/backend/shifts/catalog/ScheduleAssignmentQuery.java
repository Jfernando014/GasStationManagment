package com.edu.unicauca.gasstation.backend.shifts.catalog;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Persisted worksheet-date schedule, including rest rows. This is planning, never verified attendance. */
public interface ScheduleAssignmentQuery {
    List<Assignment> read(LocalDate fromInclusive, LocalDate toInclusive);
    record Assignment(LocalDate date, UUID workerId, String shiftCode, boolean support) {
        public Assignment(LocalDate date, UUID workerId, String shiftCode) { this(date, workerId, shiftCode, false); }
    }
}
