package com.tmc.attendance.service;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tmc.attendance.contracts.AttendanceEvent;
import com.tmc.attendance.contracts.AttendanceStatus;
import com.tmc.attendance.contracts.Direction;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** Unit test cho AttendanceEventListener: khử trùng lặp theo transactionId và gắn cờ QR dùng lặp theo nonce. */
class AttendanceEventListenerTest {

    @Test
    void skipsFlagCheckWhenTransactionIsDuplicate() {
        AttendanceRecordRepository repo = mock(AttendanceRecordRepository.class);
        AttendanceEvent event = sampleEvent("tx-1", "kiosk-1", "nonce-abc");
        when(repo.insertIfAbsent(event)).thenReturn(false);

        AttendanceEventListener listener = new AttendanceEventListener(repo);
        listener.onAttendanceRecorded(event);

        verify(repo, never()).existsOtherWithSameNonce(anyString(), anyString());
        verify(repo, never()).flagByNonce(anyString(), anyString());
    }

    @Test
    void flagsDuplicateNonceAcrossDifferentKiosks() {
        AttendanceRecordRepository repo = mock(AttendanceRecordRepository.class);
        AttendanceEvent event = sampleEvent("tx-2", "kiosk-2", "nonce-abc");
        when(repo.insertIfAbsent(event)).thenReturn(true);
        when(repo.existsOtherWithSameNonce("nonce-abc", "tx-2")).thenReturn(true);

        AttendanceEventListener listener = new AttendanceEventListener(repo);
        listener.onAttendanceRecorded(event);

        verify(repo).flagByNonce("nonce-abc", AttendanceEventListener.FLAG_DUPLICATE_QR_NONCE);
    }

    @Test
    void doesNotFlagWhenNonceIsUnique() {
        AttendanceRecordRepository repo = mock(AttendanceRecordRepository.class);
        AttendanceEvent event = sampleEvent("tx-3", "kiosk-1", "nonce-unique");
        when(repo.insertIfAbsent(event)).thenReturn(true);
        when(repo.existsOtherWithSameNonce("nonce-unique", "tx-3")).thenReturn(false);

        AttendanceEventListener listener = new AttendanceEventListener(repo);
        listener.onAttendanceRecorded(event);

        verify(repo, never()).flagByNonce(anyString(), anyString());
    }

    @Test
    void appliesVerificationVerdictForKnownTransaction() {
        AttendanceRecordRepository repo = mock(AttendanceRecordRepository.class);
        AttendanceEvent verdict = sampleEvent("tx-4", "kiosk-1", "nonce-4");
        when(repo.insertIfAbsent(verdict)).thenReturn(false);
        when(repo.resolvePendingVerification("tx-4", AttendanceStatus.CONFIRMED)).thenReturn(true);

        new AttendanceEventListener(repo).onAttendanceRecorded(verdict);

        verify(repo).resolvePendingVerification("tx-4", AttendanceStatus.CONFIRMED);
        verify(repo, never()).flagByNonce(anyString(), anyString());
    }

    private static AttendanceEvent sampleEvent(String txId, String kioskId, String nonce) {
        return new AttendanceEvent(
                txId,
                "E001",
                "dev-1",
                kioskId,
                "site-01",
                Direction.IN,
                Instant.parse("2026-11-29T08:00:00Z"),
                AttendanceStatus.CONFIRMED,
                nonce);
    }
}
