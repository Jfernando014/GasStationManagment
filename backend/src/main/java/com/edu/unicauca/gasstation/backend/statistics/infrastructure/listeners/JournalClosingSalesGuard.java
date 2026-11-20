package com.edu.unicauca.gasstation.backend.statistics.infrastructure.listeners;

import com.edu.unicauca.gasstation.backend.sales.JournalClosedEvent;
import com.edu.unicauca.gasstation.backend.sales.SellerCloseQuery;
import com.edu.unicauca.gasstation.backend.shifts.daystaff.DayStaff;
import com.edu.unicauca.gasstation.backend.shifts.daystaff.DayStaffQuery;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Synchronous pre-commit protection for the missing-submission case, using public source contracts only.
 * An exception rolls back the journal and its publications so the seller can correct and retry the close.
 * Confirmed historical snapshots are never read or rewritten here. Partial-close policy is unchanged.
 */
@Component
public class JournalClosingSalesGuard {
    private final SellerCloseQuery sales;
    private final DayStaffQuery staff;

    public JournalClosingSalesGuard(SellerCloseQuery sales, DayStaffQuery staff) {
        this.sales = sales;
        this.staff = staff;
    }

    @EventListener
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public void requireRecordedCloses(JournalClosedEvent event) {
        var closes = sales.findVendorClosesByDate(event.journalDate());
        if (closes == null) {
            throw new IllegalStateException("No se pudo comprobar los cierres de vendedores. Reintente el cierre de jornada.");
        }
        if (!closes.isEmpty()) return;

        DayStaff day = staff.getDayStaff(event.journalDate());
        if (day == null || !event.journalDate().equals(day.date())
                || day.step1Status() != DayStaff.Step1Status.CONFIRMED || !day.noveltiesApplied()) {
            throw new IllegalStateException("Confirme el personal antes de cerrar una jornada sin cierres de vendedores.");
        }
        if (!day.members().isEmpty()) {
            throw new IllegalStateException("Hay vendedores asignados sin cierres guardados. Guarde sus cierres y reintente cerrar la jornada.");
        }
    }
}
