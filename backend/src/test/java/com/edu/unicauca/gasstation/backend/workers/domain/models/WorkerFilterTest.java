package com.edu.unicauca.gasstation.backend.workers.domain.models;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class WorkerFilterTest {

    @ParameterizedTest(name = "\"{0}\": {1}")
    @CsvSource(nullValues = "null", value = {"null, false", "'', false", "'   ', false", "' ana ', true"})
    void hasSearchOnlyWithText(String search, boolean expected) {
        assertThat(new WorkerFilter(null, null, search).hasSearch()).isEqualTo(expected);
    }
}
