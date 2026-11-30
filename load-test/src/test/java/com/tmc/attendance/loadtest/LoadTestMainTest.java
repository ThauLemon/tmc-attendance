package com.tmc.attendance.loadtest;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class LoadTestMainTest {

    @Test
    void p95UsesNearestRank() {
        assertEquals(95, LoadTestMain.percentile(Arrays.asList(10L, 20L, 30L, 40L, 95L), 95));
    }

    @Test
    void p95OfEmptyInputIsZero() {
        assertEquals(0, LoadTestMain.percentile(List.of(), 95));
    }
}
