package com.tmc.attendance.loadtest;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void distributesScansEvenlyAcrossDevices() {
        assertArrayEquals(new int[] {4, 4, 3}, LoadTestMain.distribute(11, 3));
        assertEquals(800, Arrays.stream(LoadTestMain.distribute(800, 200)).sum());
    }

    @Test
    void onlyConfirmedScansCountAsSuccess() {
        LoadTestMain.RunResult result = new LoadTestMain.RunResult(List.of(
                new LoadTestMain.Sample(50, "CONFIRMED", null),
                new LoadTestMain.Sample(40, "REJECTED", "QR đã hết hạn"),
                new LoadTestMain.Sample(60, "PENDING_VERIFICATION", null)), 0, 1000);

        assertEquals(1, result.confirmed());
        assertEquals(2, result.notConfirmedByReason().size());
        assertTrue(result.report(LoadTestOptions.parse(new String[0])).contains("ĐẠT"));
    }

    @Test
    void parsesNamedAndLegacyArguments() {
        LoadTestOptions named = LoadTestOptions.parse(new String[] {
                "--kiosk", "http://kiosk-1:8080/", "--scans", "50", "--devices", "100"});
        assertEquals("http://kiosk-1:8080", named.kioskUrl());
        assertEquals(50, named.devices()); // không cần nhiều thiết bị hơn số lượt quét

        LoadTestOptions legacy = LoadTestOptions.parse(new String[] {"http://localhost:8083", "800", "40"});
        assertEquals("http://localhost:8083", legacy.kioskUrl());
        assertEquals(800, legacy.scans());

        assertThrows(IllegalArgumentException.class, () -> LoadTestOptions.parse(new String[] {"--scans", "0"}));
    }
}
