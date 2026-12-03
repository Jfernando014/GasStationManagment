package com.edu.unicauca.gasstation.backend.shifts.infrastructure.adapters;

import com.edu.unicauca.gasstation.backend.shifts.catalog.ScheduleAssignmentQuery;
import com.edu.unicauca.gasstation.backend.shifts.domain.repositories.ShiftAssignmentRepository;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional(readOnly = true)
public class ScheduleAssignmentQueryAdapter implements ScheduleAssignmentQuery {
    private final ShiftAssignmentRepository assignments;
    public ScheduleAssignmentQueryAdapter(ShiftAssignmentRepository assignments) { this.assignments = assignments; }
    @Override public List<Assignment> read(LocalDate from, LocalDate to) {
        if (to.isBefore(from) || ChronoUnit.DAYS.between(from, to) >= 366)
            throw new IllegalArgumentException("Schedule range must contain 1..366 dates");
        return assignments.findByWorkDateBetween(from, to).stream()
                .map(row -> new Assignment(row.getWorkDate(), row.getWorkerId(), row.getShiftCode().getCode(),
                        row.getShiftCode().getRole() != null && "APOYO".equals(row.getShiftCode().getRole().getName()))).toList();
    }
}
