package com.edu.unicauca.gasstation.backend.sales.infrastructure.adapters;

import com.edu.unicauca.gasstation.backend.sales.domain.calculation.DistributionCalculation.Assignment;
import com.edu.unicauca.gasstation.backend.sales.domain.repositories.SalesAssignmentReadPort;
import com.edu.unicauca.gasstation.backend.shifts.catalog.ScheduleAssignmentQuery;
import java.time.YearMonth;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class StoredSalesAssignmentAdapter implements SalesAssignmentReadPort {
    private final ScheduleAssignmentQuery schedule;
    public StoredSalesAssignmentAdapter(ScheduleAssignmentQuery schedule) { this.schedule = schedule; }
    @Override public List<Assignment> findAssignments(YearMonth month) {
        return schedule.read(month.atDay(1), month.atEndOfMonth()).stream()
                .map(row -> new Assignment(row.date(), row.workerId(), row.shiftCode(), row.support())).toList();
    }
}
