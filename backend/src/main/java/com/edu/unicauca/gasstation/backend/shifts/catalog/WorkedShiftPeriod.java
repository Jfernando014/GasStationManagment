package com.edu.unicauca.gasstation.backend.shifts.catalog;

import java.util.Optional;
import java.util.Set;

/** Historical interpretation of stored worked codes; does not query the mutable active catalog. */
public final class WorkedShiftPeriod {
    private static final Set<String> DAY_CODES = Set.of(
            "DIA", "DIA6", "9-6", "12-7", "6-9y5-9", "2-9pm", "6-9am", "2-6pm", "6-9y2-6");

    private WorkedShiftPeriod() { }

    public static Optional<String> of(String code) {
        if (code == null) return Optional.empty();
        if ("NOCHE".equals(code)) return Optional.of("NIGHT");
        if (DAY_CODES.contains(code)) return Optional.of("DAY");
        return CustomShiftCode.segmentsOf(code)
                .map(segments -> CustomShiftCode.isNight(segments) ? "NIGHT" : "DAY");
    }
}
