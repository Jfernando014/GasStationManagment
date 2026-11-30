package com.edu.unicauca.gasstation.backend.sales.infrastructure.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;

import com.edu.unicauca.gasstation.backend.sales.domain.models.SavingsFundDaySummary;
import com.edu.unicauca.gasstation.backend.sales.domain.models.SavingsFundMovement;
import com.edu.unicauca.gasstation.backend.sales.domain.models.SavingsFundMovementType;
import com.edu.unicauca.gasstation.backend.sales.domain.repositories.SavingsFundMovementRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SavingsFundSummaryTest {

    @Mock
    private SavingsFundMovementRepository repository;

    private final List<SavingsFundMovement> store = new ArrayList<>();
    private SavingsFundServiceImpl service;

    @BeforeEach
    void setUp() {
        lenient().when(repository.save(any(SavingsFundMovement.class))).thenAnswer(i -> {
            SavingsFundMovement m = i.getArgument(0);
            store.add(m);
            return m;
        });
        lenient().when(repository.existsContributionOn(any())).thenAnswer(i ->
                store.stream().anyMatch(m -> m.getMovementType() == SavingsFundMovementType.CONTRIBUTION
                        && m.getMovementDate().equals(i.getArgument(0))));
        lenient().when(repository.findUpTo(any())).thenAnswer(i -> {
            LocalDate date = i.getArgument(0);
            return store.stream().filter(m -> !m.getMovementDate().isAfter(date)).toList();
        });
        lenient().when(repository.findAll()).thenAnswer(i -> new ArrayList<>(store));
        service = new SavingsFundServiceImpl(repository);
    }

    private static BigDecimal cop(long value) {
        return BigDecimal.valueOf(value);
    }

    private static LocalDate august(int day) {
        return LocalDate.of(2026, 8, day);
    }

    private void saveEveryDay(int fromDay, int toDay) {
        for (int day = fromDay; day <= toDay; day++) {
            service.registerContribution(august(day), cop(250_000), null);
        }
    }

    /** 250.000 are saved every day from August 1 up to {@code savedUntil}; the payment is made that last day. */
    @ParameterizedTest(name = "guardado hasta el {0}, pago {1}, resumen del {2}")
    @CsvSource({
            // an empty fund summarizes to zero
            "0,  0,       5,  0,       0,      0,       0",
            // the daily contribution adds to the previous balance
            "16, 0,       16, 3750000, 250000, 0,       4000000",
            // a payment of the same day lowers the accumulated balance
            "16, 1000000, 16, 3750000, 250000, 1000000, 3000000",
            // a day without movements keeps the balance
            "16, 0,       20, 4000000, 0,      0,       4000000",
            // movements after the date are ignored
            "16, 0,       5,  1000000, 250000, 0,       1250000"})
    void summarizesTheFundOfADay(int savedUntil, long payment, int day, long previous, long contribution,
                                 long payments, long accumulated) {
        saveEveryDay(1, savedUntil);
        if (payment > 0) {
            service.registerPayment(august(savedUntil), cop(payment), "Rent");
        }

        SavingsFundDaySummary summary = service.summarize(august(day));

        assertEquals(0, cop(previous).compareTo(summary.previousBalance()));
        assertEquals(0, cop(contribution).compareTo(summary.contribution()));
        assertEquals(0, cop(payments).compareTo(summary.payments()));
        assertEquals(0, cop(accumulated).compareTo(summary.accumulatedBalance()));
    }

    @Test
    void accumulatedBalanceAlwaysMatchesGetBalanceAt() {
        saveEveryDay(1, 16);
        service.registerPayment(august(10), cop(500_000), "Partial payment");

        for (int day = 1; day <= 20; day++) {
            assertEquals(0, service.getBalanceAt(august(day)).compareTo(service.summarize(august(day)).accumulatedBalance()),
                    "Different balance on August " + day);
        }
    }
}
