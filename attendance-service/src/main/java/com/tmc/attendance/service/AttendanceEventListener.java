package com.tmc.attendance.service;

import com.tmc.attendance.contracts.AttendanceEvent;
import com.tmc.attendance.contracts.AttendanceMessaging;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Idempotent consumer: nhận AttendanceEvent từ kiosk và ghi PostgreSQL (ADR-04).
 * Phát hiện và gắn cờ khi cùng một nonce xuất hiện ở nhiều kiosk lúc mất WAN (đánh đổi ở ADR-09).
 */
@Component
public class AttendanceEventListener {

    public static final String FLAG_DUPLICATE_QR_NONCE = "DUPLICATE_QR_NONCE";
    private static final Logger log = LoggerFactory.getLogger(AttendanceEventListener.class);

    private final AttendanceRecordRepository repository;

    public AttendanceEventListener(AttendanceRecordRepository repository) {
        this.repository = repository;
    }

    @Transactional
    @RabbitListener(queues = AttendanceMessaging.QUEUE)
    public void onAttendanceRecorded(AttendanceEvent event) {
        if (!repository.insertIfAbsent(event)) {
            // Cùng transactionId: hoặc là gửi lặp (bỏ qua), hoặc là kết luận đối soát ADR-10 cho bản ghi
            // trước đó còn PENDING_VERIFICATION.
            if (repository.resolvePendingVerification(event.transactionId(), event.status())) {
                log.info("Cập nhật kết luận đối soát {} → {}", event.transactionId(), event.status());
            } else {
                log.info("Bỏ qua bản ghi trùng {}", event.transactionId());
            }
            return;
        }

        String nonce = event.nonce();
        if (nonce != null && !nonce.isBlank()
                && repository.existsOtherWithSameNonce(nonce, event.transactionId())) {
            repository.flagByNonce(nonce, FLAG_DUPLICATE_QR_NONCE);
            log.warn("Cảnh báo QR dùng lặp (ADR-09): employee={} nonce={} kiosk={} tx={}",
                    event.employeeId(), nonce, event.kioskId(), event.transactionId());
        } else {
            log.info("Ghi nhận {} {} tại {}", event.employeeId(), event.direction(), event.kioskId());
        }
    }
}
