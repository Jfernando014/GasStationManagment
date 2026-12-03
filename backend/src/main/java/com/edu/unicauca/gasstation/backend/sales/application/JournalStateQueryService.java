package com.edu.unicauca.gasstation.backend.sales.application;

import com.edu.unicauca.gasstation.backend.sales.JournalStateQuery;
import com.edu.unicauca.gasstation.backend.sales.domain.JournalRepository;
import com.edu.unicauca.gasstation.backend.sales.domain.JournalStatus;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.StatisticsPeriod;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class JournalStateQueryService implements JournalStateQuery {
    private final JournalRepository journals;
    @Override public List<Day> read(LocalDate from, LocalDate to) {
        StatisticsPeriod.validate(from, to, 0);
        return journals.findByDateBetweenOrderByDateAsc(from, to).stream()
                .map(day -> new Day(day.getDate(), day.getStatus() == JournalStatus.CLOSED ? State.CLOSED : State.OPEN)).toList();
    }
}
