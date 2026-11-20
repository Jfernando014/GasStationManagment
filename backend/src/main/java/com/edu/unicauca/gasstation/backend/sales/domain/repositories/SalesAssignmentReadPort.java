package com.edu.unicauca.gasstation.backend.sales.domain.repositories;

import com.edu.unicauca.gasstation.backend.sales.domain.calculation.DistributionCalculation.Assignment;
import java.time.YearMonth;
import java.util.List;

/** Planned worksheet-date assignments through the public Shifts schedule query; never attendance. */
public interface SalesAssignmentReadPort {
    List<Assignment> findAssignments(YearMonth month);
}
