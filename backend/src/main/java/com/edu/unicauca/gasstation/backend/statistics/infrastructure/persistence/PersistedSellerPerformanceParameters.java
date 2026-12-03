package com.edu.unicauca.gasstation.backend.statistics.infrastructure.persistence;

import com.edu.unicauca.gasstation.backend.statistics.domain.calculation.SellerPerformance.*;
import com.edu.unicauca.gasstation.backend.statistics.domain.ports.SellerPerformanceParameterSource.Snapshot;
import com.edu.unicauca.gasstation.backend.statistics.domain.repositories.ShiftSaleHistoryRepository;
import com.edu.unicauca.gasstation.backend.shifts.holidays.HolidayQuery;
import com.edu.unicauca.gasstation.backend.shifts.spi.ScheduleWorkerDirectory;
import com.edu.unicauca.gasstation.backend.shifts.catalog.ShiftExternalService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Append-only approved revisions. No aggregate target allocation, current-catalog historical inference or identity factors. */
@Repository
@Transactional(readOnly = true)
public class PersistedSellerPerformanceParameters {
    private final JdbcTemplate jdbc;
    private final ShiftSaleHistoryRepository history;
    private final HolidayQuery holidays;
    private final ScheduleWorkerDirectory workers;
    private final ShiftExternalService shifts;
    public PersistedSellerPerformanceParameters(JdbcTemplate jdbc, ShiftSaleHistoryRepository history, HolidayQuery holidays, ScheduleWorkerDirectory workers, ShiftExternalService shifts) {
        this.jdbc = jdbc; this.history = history; this.holidays = holidays; this.workers = workers; this.shifts = shifts;
    }
    public record TargetInput(UUID workerId, LocalDate from, LocalDate to, Measure measure, String unit, BigDecimal amount, String source, String workedCode) {
        public TargetInput(UUID workerId,LocalDate from,LocalDate to,Measure measure,String unit,BigDecimal amount,String source) { this(workerId,from,to,measure,unit,amount,source,null); }
    }
    public record MultiplierInput(LocalDate from, LocalDate to, Measure measure, ShiftPeriod period, String unit, BigDecimal multiplier, String source) { }
    public record ClassificationInput(String workedCode, LocalDate from, LocalDate to, ShiftPeriod period, String source) { }
    public Map<String, Object> list(Window window) {
        return Map.of("targets", jdbc.queryForList("SELECT * FROM statistics_individual_target WHERE date_from <= ? AND date_to >= ? ORDER BY id DESC", window.to(), window.from()),
                "multipliers", jdbc.queryForList("SELECT * FROM statistics_shift_multiplier WHERE date_from <= ? AND date_to >= ? ORDER BY id DESC", window.to(), window.from()),
                "classifications", jdbc.queryForList("SELECT * FROM statistics_shift_classification WHERE date_from <= ? AND date_to >= ? ORDER BY id DESC", window.to(), window.from()));
    }
    @Transactional public Map<String, Object> registerTarget(TargetInput input, String actor) {
        require(input, "Target required"); checkedWindow(input.from(), input.to());
        require(input.measure(), "Measure required"); text(input.source(), 500); numeric(input.amount(), false);
        if (!input.measure().unit().equals(input.unit())) throw new IllegalArgumentException("Target unit must match measure");
        require(input.workerId(), "Worker required");
        if (input.workerId().equals(new UUID(0,0))) throw new IllegalArgumentException("Nonzero worker UUID required");
        if (!workers.getWorkersByIds(List.of(input.workerId())).containsKey(input.workerId())
                && jdbc.queryForObject("SELECT count(*) FROM statistics_shift_sale WHERE worker_id=?",Integer.class,input.workerId()) == 0)
            throw new IllegalArgumentException("Unknown worker UUID");
        if(input.workedCode()!=null) {
            text(input.workedCode(),100);
            if(shifts.findShiftCodeIdByCode(input.workedCode()).isEmpty() && jdbc.queryForObject("SELECT count(*) FROM statistics_shift_sale WHERE worked_code=?",Integer.class,input.workedCode())==0) throw new IllegalArgumentException("Unknown worked code");
        }
        return jdbc.queryForMap("INSERT INTO statistics_individual_target(worker_id,date_from,date_to,measure,unit,amount,source,created_by,worked_code) VALUES (?,?,?,?,?,?,?,?,?) RETURNING *",
                input.workerId(), input.from(), input.to(), input.measure().name(), input.unit(), input.amount(), input.source().trim(), actor,input.workedCode());
    }
    @Transactional public Map<String, Object> registerMultiplier(MultiplierInput input, String actor) {
        require(input, "Multiplier required"); checkedWindow(input.from(), input.to());
        require(input.measure(), "Measure required"); require(input.period(), "Period required"); text(input.source(), 500); numeric(input.multiplier(), true);
        if (!"DIMENSIONLESS".equals(input.unit())) throw new IllegalArgumentException("Multiplier unit must be DIMENSIONLESS");
        return jdbc.queryForMap("INSERT INTO statistics_shift_multiplier(date_from,date_to,measure,period,unit,multiplier,source,created_by) VALUES (?,?,?,?,?,?,?,?) RETURNING *",
                input.from(), input.to(), input.measure().name(), input.period().name(), input.unit(), input.multiplier(), input.source().trim(), actor);
    }
    @Transactional public Map<String, Object> registerClassification(ClassificationInput input, String actor) {
        require(input, "Classification required"); checkedWindow(input.from(), input.to()); require(input.period(), "Period required");
        text(input.workedCode(), 100); text(input.source(), 500);
        if (shifts.findShiftCodeIdByCode(input.workedCode()).isEmpty()
                && jdbc.queryForObject("SELECT count(*) FROM statistics_shift_sale WHERE worked_code=?",Integer.class,input.workedCode()) == 0)
            throw new IllegalArgumentException("Unknown exact worked code");
        // Serialize competing registrations for one exact code; overlapping revisions must share the exact window.
        jdbc.queryForList("SELECT pg_advisory_xact_lock(hashtext(?))", input.workedCode());
        if (jdbc.queryForObject("SELECT count(*) FROM statistics_shift_classification WHERE worked_code=? AND date_from <= ? AND date_to >= ? AND NOT (date_from=? AND date_to=?)",
                Integer.class, input.workedCode(), input.to(), input.from(), input.from(), input.to()) > 0)
            throw new IllegalArgumentException("Classification validity overlaps another window for this code");
        return jdbc.queryForMap("INSERT INTO statistics_shift_classification(worked_code,date_from,date_to,period,source,created_by) VALUES (?,?,?,?,?,?) RETURNING *",
                input.workedCode(), input.from(), input.to(), input.period().name(), input.source().trim(), actor);
    }
    public Snapshot read(Window window, Measure measure) {
        var targets = approvedTargets(window,measure,null);
        var factors = jdbc.query("SELECT DISTINCT ON (period) * FROM statistics_shift_multiplier WHERE date_from=? AND date_to=? AND measure=? ORDER BY period,id DESC",
                (r,n) -> new ShiftMultiplier(window, measure, ShiftPeriod.valueOf(r.getString("period")),r.getBigDecimal("multiplier"),provenance(r.getLong("id"),r.getString("source"))),window.from(),window.to(),measure.name());
        var rules = jdbc.query("SELECT DISTINCT ON (worked_code,date_from,date_to) * FROM statistics_shift_classification WHERE date_from <= ? AND date_to >= ? ORDER BY worked_code,date_from,date_to,id DESC",
                (r,n) -> new Rule(r.getString("worked_code"),r.getObject("date_from",LocalDate.class),r.getObject("date_to",LocalDate.class),ShiftPeriod.valueOf(r.getString("period")),provenance(r.getLong("id"),r.getString("source"))), window.to(),window.from());
        var sales = history.readRange(window.from(),window.to()).sales();
        var calendars = new HashMap<Integer,Set<LocalDate>>();
        var classifications = new ArrayList<ShiftClassification>();
        for (var sale : sales) {
            LocalDate date = sale.identity().journalDate();
            var applicable = rules.stream().filter(rule -> rule.code().equals(sale.workedCode()) && !date.isBefore(rule.from()) && !date.isAfter(rule.to())).toList();
            if (applicable.size() > 1) throw new IllegalStateException("Ambiguous historical classification");
            if (applicable.size() == 1) classifications.add(new ShiftClassification(sale.identity(), applicable.getFirst().period(),
                    calendars.computeIfAbsent(date.getYear(), year -> Objects.requireNonNull(holidays.getHolidays(LocalDate.of(year,1,1),LocalDate.of(year,12,31)), "Holiday calendar response")).contains(date)
                            ? DayType.HOLIDAY : DayType.REGULAR, applicable.getFirst().source() + "; HolidayQuery Colombia"));
        }
        return new Snapshot(targets, classifications, factors);
    }
    public List<IndividualTarget> approvedTargets(Window window,Measure measure,String workedCode) {
        return jdbc.query("SELECT DISTINCT ON (worker_id) * FROM statistics_individual_target WHERE date_from=? AND date_to=? AND measure=? AND worked_code IS NOT DISTINCT FROM CAST(? AS varchar) ORDER BY worker_id,id DESC",
                (r,n)->new IndividualTarget(r.getObject("worker_id",UUID.class),window,measure,r.getBigDecimal("amount"),provenance(r.getLong("id"),r.getString("source"))),window.from(),window.to(),measure.name(),workedCode);
    }
    private record Rule(String code, LocalDate from, LocalDate to, ShiftPeriod period, String source) { }
    private static String provenance(long id, String source) { return "registered revision " + id + ": " + source; }
    private static void numeric(BigDecimal value, boolean positive) {
        require(value, "Value required");
        if (value.signum() < 0 || (positive && value.signum() == 0) || value.compareTo(BigDecimal.TEN.pow(18)) >= 0 || Math.max(0,value.stripTrailingZeros().scale()) > 12)
            throw new IllegalArgumentException("Value must be nonnegative, below 10^18 and exact at 12 decimals; multipliers must be positive");
    }
    private static void text(String value, int maximum) { if (value == null || value.isBlank() || value.length() > maximum) throw new IllegalArgumentException("Valid text and provenance required"); }
    private static void require(Object value, String message) { if (value == null) throw new IllegalArgumentException(message); }
    private static Window checkedWindow(LocalDate from, LocalDate to) { require(from,"From required");require(to,"To required");return new Window(from,to); }
}
