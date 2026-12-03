package com.edu.unicauca.gasstation.backend.sales.application;

import com.edu.unicauca.gasstation.backend.inventory.ProductCategory;
import com.edu.unicauca.gasstation.backend.sales.BasketSalesReadPort;
import com.edu.unicauca.gasstation.backend.sales.ConfirmedSalesQuery;
import com.edu.unicauca.gasstation.backend.sales.BasketSalesReadPort.Sale;
import com.edu.unicauca.gasstation.backend.sales.WorkedShiftsReadPort;
import com.edu.unicauca.gasstation.backend.sales.WorkedShiftsReadPort.WorkedShift;
import com.edu.unicauca.gasstation.backend.sales.api.dto.BasketStatisticsResponse;
import com.edu.unicauca.gasstation.backend.sales.api.dto.BasketStatisticsResponse.*;
import com.edu.unicauca.gasstation.backend.sales.api.dto.StatisticsChartResponse;
import com.edu.unicauca.gasstation.backend.sales.api.dto.StatisticsChartResponse.*;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.*;
import com.edu.unicauca.gasstation.backend.sales.exception.StatisticsSourceException;
import com.edu.unicauca.gasstation.backend.shifts.spi.ScheduleWorkerDirectory;
import java.math.*;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Supplier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/** Read-only orchestration. Missing adapters remain missing; no fallback production data. */
@Service
@org.springframework.transaction.annotation.Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
public class BasketStatisticsService {
    private final ObjectProvider<BasketSalesReadPort> sales;
    private final ObjectProvider<WorkedShiftsReadPort> attendance;
    private final ScheduleWorkerDirectory workers;
    private final ObjectProvider<ConfirmedSalesQuery> confirmed;

    public BasketStatisticsService(ObjectProvider<BasketSalesReadPort> sales,
            ObjectProvider<WorkedShiftsReadPort> attendance, ScheduleWorkerDirectory workers) {
        this(sales, attendance, workers, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public BasketStatisticsService(ObjectProvider<BasketSalesReadPort> sales,
            ObjectProvider<WorkedShiftsReadPort> attendance, ScheduleWorkerDirectory workers,
            ObjectProvider<ConfirmedSalesQuery> confirmed) {
        this.sales = sales;
        this.attendance = attendance;
        this.workers = workers;
        this.confirmed = confirmed;
    }

    public BasketStatisticsResponse read(LocalDate from, LocalDate to, UUID workerId,
            ProductCategory category, StatisticsPeriod period, int scale) {
        var detail = readDetail(from, to, workerId, category, period, scale);
        var history = confirmed == null ? null : confirmed.getIfAvailable();
        if (history == null || category != null) return detail;
        var range = readSource(() -> history.read(from, to).validateFor(from, to));
        return new BasketStatisticsResponse(from, to, workerId, category, period, detail.moneyUnit(),
                detail.quantityUnit(), detail.workedShiftsAvailability(), detail.workedShiftsReason(),
                detail.summary(), detail.groups(), detail.charts(), detail.products(),
                confirmedAmounts(range, workerId, period, scale));
    }

    private ConfirmedAmounts confirmedAmounts(ConfirmedSalesQuery.Range range, UUID workerId, StatisticsPeriod period, int scale) {
        if (!range.hasConfirmedDays()) return new ConfirmedAmounts("UNAVAILABLE", "UNAVAILABLE", null, List.of(), range.coverage(), List.of());
        var byWorker = new TreeMap<UUID, List<ConfirmedSalesQuery.SellerShift>>();
        var daily = new TreeMap<LocalDate, BigDecimal>();
        if (workerId == null) range.coverage().stream().filter(ConfirmedSalesQuery.Range::confirmed)
                .forEach(day -> daily.put(day.date(), BigDecimal.ZERO));
        range.sales().stream().filter(sale -> workerId == null || workerId.equals(sale.workerId())).forEach(sale -> {
            byWorker.computeIfAbsent(sale.workerId(), ignored -> new ArrayList<>()).add(sale);
            daily.merge(sale.date(), sale.basketCop(), BigDecimal::add);
        });
        var total = daily.isEmpty() ? null : daily.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        var sellers = byWorker.values().stream().map(shifts -> {
            var last = shifts.getLast();
            var amount = shifts.stream().map(ConfirmedSalesQuery.SellerShift::basketCop).reduce(BigDecimal.ZERO, BigDecimal::add);
            return new SellerAmount(last.workerId(), last.vendorName(), last.vendorDocument(), amount, shifts.size(),
                    divide(amount, BigDecimal.valueOf(shifts.size()), scale),
                    total.signum() > 0 && amount.signum() >= 0 ? divide(amount.movePointRight(2), total, scale) : null);
        }).sorted(Comparator.comparing(SellerAmount::amount).reversed().thenComparing(SellerAmount::workerId)).toList();
        var bars = new Series("seller-confirmed-basket", "Canastilla Dominus por vendedor", ChartType.BAR,
                Metric.RECORDED_AMOUNT, Unit.COP, null, null, sellers.stream().filter(seller -> seller.amount().signum() >= 0).map(seller -> new Point(
                        seller.workerName() == null ? seller.document() : seller.workerName(), null,
                        seller.amount(), (int) seller.recordedShifts(), null, null)).toList());
        var trend = new Series("confirmed-basket", "Canastilla Dominus confirmada", ChartType.LINE, Metric.RECORDED_AMOUNT,
                        Unit.COP, workerId, null, StatisticsSeries.aggregate(daily.entrySet().stream()
                        .filter(row -> row.getValue().signum() >= 0)
                        .map(row -> new StatisticsSeries.Value(row.getKey(), row.getValue())).toList(), period, scale).stream()
                        .map(row -> new Point(row.start().toString(), row.start(), row.total(), row.observations(), row.change(), row.changePercent())).toList());
        String coverage = range.complete() ? "AVAILABLE" : "PARTIAL";
        return new ConfirmedAmounts(total == null ? "NO_DATA" : coverage, sellers.isEmpty() ? "NO_DATA" : coverage,
                total, sellers, range.coverage(), List.of(bars, trend));
    }

    private BasketStatisticsResponse readDetail(LocalDate from, LocalDate to, UUID workerId,
            ProductCategory category, StatisticsPeriod period, int scale) {
        StatisticsPeriod.validate(from, to, scale);
        Objects.requireNonNull(period, "period");
        if (new UUID(0, 0).equals(workerId)) throw new IllegalArgumentException("Valid worker UUID required");
        var port = sales.getIfAvailable();
        if (port == null) return empty(from, to, workerId, category, period, scale, Availability.UNAVAILABLE, "SALES_SOURCE_NOT_CONNECTED");
        var snapshot = readSource(() -> port.read(from, to));
        if (snapshot == null) throw new StatisticsSourceException("Sales source returned no snapshot");
        if (!snapshot.available()) return empty(from, to, workerId, category, period, scale, Availability.UNAVAILABLE,
                snapshot.reason() == null ? "SALES_SOURCE_UNAVAILABLE" : snapshot.reason());
        var ids = new HashSet<String>();
        for (var row : snapshot.sales()) {
            if (!ids.add(row.id()) || row.date().isBefore(from) || row.date().isAfter(to))
                throw new StatisticsSourceException("Sales source returned duplicate IDs or out-of-range dates");
        }
        var selected = snapshot.sales().stream().filter(s -> (workerId == null || workerId.equals(s.workerId()))
                && (category == null || category == s.category())).toList();

        var verified = workedShifts(from, to, workerId, selected);
        var total = amount(selected);
        if (selected.isEmpty()) {
            Long shifts = verified.available() ? (long) verified.shifts().size() : null;
            var zero = new Summary(BigDecimal.ZERO, BigDecimal.ZERO, 0, shifts,
                    shifts == null ? null : divide(BigDecimal.ZERO, BigDecimal.valueOf(shifts), scale));
            return new BasketStatisticsResponse(from, to, workerId, category, period, "COP", "PRODUCT_UNITS",
                    verified.available() ? Availability.AVAILABLE : Availability.UNAVAILABLE, verified.reason(), zero, List.of(),
                    StatisticsChartResponse.of(Source.REAL_HISTORICAL_SALES, Availability.AVAILABLE,
                            "CONFIRMED_NO_PRODUCT_SALES_FOR_FILTERS", from, to, scale, List.of(
                                    new Series("confirmed-zero-amount", "Sin ventas de producto registradas", ChartType.BAR, Metric.RECORDED_AMOUNT, Unit.COP, workerId, category,
                                            List.of(new Point(from + "/" + to, null, BigDecimal.ZERO, 0, null, null))),
                                    new Series("confirmed-zero-quantity", "Sin unidades de producto registradas", ChartType.BAR, Metric.RECORDED_QUANTITY, Unit.PRODUCT_UNITS, workerId, category,
                                            List.of(new Point(from + "/" + to, null, BigDecimal.ZERO, 0, null, null))))));
        }
        var names = readSource(() -> Objects.requireNonNull(workers.getWorkersByIds(selected.stream().map(Sale::workerId).distinct().toList()), "Worker directory"));
        record Key(UUID worker, ProductCategory category) { }
        var grouped = new TreeMap<Key, List<Sale>>(Comparator.comparing(Key::worker).thenComparing(Key::category));
        for (var row : selected) grouped.computeIfAbsent(new Key(row.workerId(), row.category()), ignored -> new ArrayList<>()).add(row);
        var groups = new ArrayList<Group>();
        var series = new ArrayList<Series>();
        for (var entry : grouped.entrySet()) {
            var key = entry.getKey();
            var rows = entry.getValue();
            var worker = names.get(key.worker());
            var count = verified.available() ? verified.shifts().stream().filter(s -> key.worker().equals(s.workerId())).count() : null;
            var groupAmount = amount(rows);
            groups.add(new Group(key.worker(), worker == null ? null : worker.fullName(), key.category(), groupAmount,
                    quantity(rows), rows.size(), divide(groupAmount.multiply(BigDecimal.valueOf(100)), total, scale),
                    count, count == null ? null : divide(groupAmount, BigDecimal.valueOf(count), scale)));
            String label = (worker == null ? key.worker().toString() : worker.fullName()) + " / " + key.category();
            for (boolean money : new boolean[]{true, false}) {
                var points = StatisticsSeries.aggregate(rows.stream().map(s -> new StatisticsSeries.Value(s.date(), money ? s.amount() : s.quantity())).toList(), period, scale)
                        .stream().map(b -> new Point(b.start().toString(), b.start(), b.total(), b.observations(), b.change(), b.changePercent())).toList();
                series.add(new Series(key.worker() + "/" + key.category() + (money ? "/amount" : "/quantity"), label,
                        ChartType.LINE, money ? Metric.RECORDED_AMOUNT : Metric.RECORDED_QUANTITY, money ? Unit.COP : Unit.PRODUCT_UNITS, key.worker(), key.category(), points));
            }
        }
        series.add(new Series("seller-category-amount", "Ventas por vendedor y categoría", ChartType.BAR,
                Metric.RECORDED_AMOUNT, Unit.COP, null, null, groups.stream().map(g -> new Point(g.workerId() + "/" + g.category(), null,
                        g.amount(), g.saleLines(), null, null)).toList()));
        series.add(new Series("seller-category-quantity", "Unidades por vendedor y categoría", ChartType.BAR,
                Metric.RECORDED_QUANTITY, Unit.PRODUCT_UNITS, null, null, groups.stream().map(g -> new Point(g.workerId() + "/" + g.category(), null,
                        g.quantity(), g.saleLines(), null, null)).toList()));
        if (total.signum() != 0)
            series.add(new Series("seller-category-participation", "Participación en el total filtrado", ChartType.BAR,
                    Metric.PARTICIPATION, Unit.PERCENT, null, null, groups.stream().map(g -> new Point(g.workerId() + "/" + g.category(), null,
                            g.participationPercent(), g.saleLines(), null, null)).toList()));
        if (verified.available())
            series.add(new Series("seller-category-average", "Promedio por turno efectivamente trabajado", ChartType.BAR,
                    Metric.AVERAGE_PER_WORKED_SHIFT, Unit.COP_PER_WORKED_SHIFT, null, null, groups.stream().map(g -> new Point(g.workerId() + "/" + g.category(), null,
                            g.averageAmountPerWorkedShift(), g.saleLines(), null, null)).toList()));
        record ProductKey(long id, ProductCategory category) { }
        var productRows = new TreeMap<ProductKey, List<Sale>>(Comparator.comparingLong(ProductKey::id).thenComparing(ProductKey::category));
        selected.forEach(row -> productRows.computeIfAbsent(new ProductKey(row.productId(), row.category()), ignored -> new ArrayList<>()).add(row));
        var products = new ArrayList<ProductGroup>();
        for (var entry : productRows.entrySet()) {
            var key = entry.getKey(); var rows = entry.getValue();
            var recordedNames = rows.stream().map(Sale::recordedProductName).filter(Objects::nonNull).distinct().sorted().toList();
            products.add(new ProductGroup(key.id(), key.category(), recordedNames, amount(rows), quantity(rows), rows.size()));
            for (boolean money : new boolean[]{true, false}) {
                series.add(new Series("product/" + key.id() + "/" + key.category() + (money ? "/amount" : "/quantity"),
                        "Producto " + key.id() + " / " + String.join(" / ", recordedNames), ChartType.LINE,
                        money ? Metric.RECORDED_AMOUNT : Metric.RECORDED_QUANTITY, money ? Unit.COP : Unit.PRODUCT_UNITS, null, key.category(),
                        StatisticsSeries.aggregate(rows.stream().map(row -> new StatisticsSeries.Value(row.date(), money ? row.amount() : row.quantity())).toList(), period, scale)
                                .stream().map(row -> new Point(row.start().toString(), row.start(), row.total(), row.observations(), row.change(), row.changePercent())).toList()));
            }
        }
        Long shiftCount = verified.available() ? (long) verified.shifts().size() : null;
        return new BasketStatisticsResponse(from, to, workerId, category, period, "COP", "PRODUCT_UNITS",
                verified.available() ? Availability.AVAILABLE : Availability.UNAVAILABLE, verified.reason(),
                new Summary(total, quantity(selected), selected.size(), shiftCount,
                        shiftCount == null ? null : divide(total, BigDecimal.valueOf(shiftCount), scale)), groups,
                StatisticsChartResponse.of(Source.REAL_HISTORICAL_SALES, Availability.AVAILABLE, null, from, to, scale, series), products);
    }

    private record Attendance(boolean available, String reason, List<WorkedShift> shifts) { }

    private Attendance workedShifts(LocalDate from, LocalDate to, UUID workerId, List<Sale> selected) {
        var port = attendance.getIfAvailable();
        if (port == null) return new Attendance(false, "WORKED_SHIFTS_SOURCE_NOT_CONNECTED", List.of());
        var snapshot = readSource(() -> port.read(from, to));
        if (snapshot == null) throw new StatisticsSourceException("Attendance source returned no snapshot");
        if (!snapshot.available()) return new Attendance(false,
                snapshot.reason() == null ? "WORKED_SHIFTS_SOURCE_UNAVAILABLE" : snapshot.reason(), List.of());
        var ids = new HashSet<String>();
        for (var shift : snapshot.shifts()) {
            if (!ids.add(shift.id()) || shift.date().isBefore(from) || shift.date().isAfter(to))
                throw new StatisticsSourceException("Attendance source returned duplicate IDs or out-of-range dates");
        }
        var shifts = snapshot.shifts().stream().filter(s -> workerId == null || workerId.equals(s.workerId())).toList();
        record WorkerDate(UUID worker, LocalDate date) { }
        var days = new HashSet<WorkerDate>();
        shifts.forEach(s -> days.add(new WorkerDate(s.workerId(), s.date())));
        if (selected.stream().anyMatch(s -> !days.contains(new WorkerDate(s.workerId(), s.date()))))
            return new Attendance(false, "SALES_WITHOUT_VERIFIED_WORKED_SHIFT", List.of());
        return new Attendance(true, null, shifts);
    }

    private BasketStatisticsResponse empty(LocalDate from, LocalDate to, UUID workerId, ProductCategory category,
            StatisticsPeriod period, int scale, Availability status, String reason) {
        return new BasketStatisticsResponse(from, to, workerId, category, period, "COP", "PRODUCT_UNITS",
                Availability.UNAVAILABLE, "NOT_EVALUATED_WITHOUT_SALES", null, List.of(),
                StatisticsChartResponse.of(Source.REAL_HISTORICAL_SALES, status, reason, from, to, scale, List.of()));
    }
    private static BigDecimal amount(List<Sale> rows) { return rows.stream().map(Sale::amount).reduce(BigDecimal.ZERO, BigDecimal::add); }
    private static BigDecimal quantity(List<Sale> rows) { return rows.stream().map(Sale::quantity).reduce(BigDecimal.ZERO, BigDecimal::add); }
    private static BigDecimal divide(BigDecimal numerator, BigDecimal denominator, int scale) {
        return denominator.signum() == 0 ? null : numerator.divide(denominator, scale, RoundingMode.HALF_EVEN);
    }
    private static <T> T readSource(Supplier<T> read) {
        try {
            return read.get();
        } catch (RuntimeException ex) {
            if (ex instanceof StatisticsSourceException source) throw source;
            throw new StatisticsSourceException("Connected statistics source returned invalid data", ex);
        }
    }
}
