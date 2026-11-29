package com.edu.unicauca.gasstation.backend.sales;

import java.time.LocalDate;
import java.util.List;

/** Public lifecycle query. Absence from the result means no journal, never a closed zero-sales day. */
public interface JournalStateQuery {
    List<Day> read(LocalDate from, LocalDate to);
    enum State { OPEN, CLOSED }
    record Day(LocalDate date, State state) { }
}
