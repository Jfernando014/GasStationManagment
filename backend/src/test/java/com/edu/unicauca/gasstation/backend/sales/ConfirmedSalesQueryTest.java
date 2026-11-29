package com.edu.unicauca.gasstation.backend.sales;

import com.edu.unicauca.gasstation.backend.sales.ConfirmedSalesQuery.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class ConfirmedSalesQueryTest {
    private final LocalDate date=LocalDate.of(2026,8,3);

    @Test void incompleteCalendarsAndSalesInUnconfirmedDatesAreRejected() {
        var sale=new SellerShift(date,UUID.randomUUID(),"001","DIA",BigDecimal.ZERO,BigDecimal.ZERO);
        assertThatThrownBy(()->new Range(List.of(new Coverage(date,"ABSENT")),List.of()).validateFor(date,date.plusDays(1)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(()->new Range(List.of(new Coverage(date,"PENDING")),List.of(sale)).validateFor(date,date))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test void aRecordedZeroAndACertifiedEmptyDayRemainDistinctFromAbsentHistory() {
        var sale=new SellerShift(date,UUID.randomUUID(),"001","DIA",BigDecimal.ZERO,BigDecimal.ZERO);
        var recorded=new Range(List.of(new Coverage(date,"PROCESSED")),List.of(sale)).validateFor(date,date);
        var empty=new Range(List.of(new Coverage(date,"PROCESSED_EMPTY")),List.of()).validateFor(date,date);
        var absent=new Range(List.of(new Coverage(date,"ABSENT")),List.of()).validateFor(date,date);
        assertThat(recorded.complete()).isTrue(); assertThat(empty.complete()).isTrue(); assertThat(absent.complete()).isFalse();
        assertThat(recorded.sales()).hasSize(1); assertThat(empty.sales()).isEmpty();
    }

    @Test void duplicateSourceClosesCannotBeCountedTwiceEvenWithDifferentWorkedCodes() {
        UUID worker=UUID.randomUUID();
        var first=new SellerShift(date,worker,"001","DIA",BigDecimal.ONE,BigDecimal.ZERO,"Original label");
        var duplicate=new SellerShift(date,worker,"001","AP_18-24",BigDecimal.ONE,BigDecimal.ZERO,"Original label");
        assertThatThrownBy(()->new Range(List.of(new Coverage(date,"PROCESSED")),List.of(first,duplicate)).validateFor(date,date))
                .isInstanceOf(IllegalStateException.class);
    }
}
