# ADR-09: Site Edge Node cho mỗi nhà máy

- **Trạng thái:** Đã chấp nhận, **chỉ thiết kế, không code ở M2**
- **Bổ sung:** ADR-02 (xử lý tại kiosk), ADR-04 (store-and-forward)
- **Liên quan:** Issue 1, Issue 2

## Bối cảnh

Với ADR-02 và ADR-04, mỗi kiosk tự quyết và tự lưu. Khi mất WAN, các kiosk trong cùng nhà máy không biết về nhau:

- cùng một QR (cùng nonce) quét được ở hai kiosk khác nhau;
- anti-passback chỉ đúng trong phạm vi một kiosk (IN ở cổng A rồi IN tiếp ở cổng B vẫn qua);
- mỗi kiosk tự tải danh sách khóa từ trung tâm, nên mất WAN thì cả nhà máy không nhận được lệnh thu hồi thiết bị.

## Quyết định

Đặt một **Site Edge Node** trong LAN của mỗi nhà máy (Bình Dương, Long An). Node này:

1. Tải danh sách khóa thiết bị từ identity-service rồi phát lại cho các kiosk trong LAN (thay cho `IdentityServiceDeviceKeySource`).
2. Giữ **nonce đã dùng** và **trạng thái IN/OUT** chung cho mọi cổng của nhà máy (thay cho `SqliteNonceRegistry` và `SqlitePresenceTracker` cục bộ).
3. Kiosk hỏi node qua LAN trước khi mở cổng, với timeout ngắn (≤ 300 ms).

**Khi node sập:** kiosk quay về chế độ cục bộ hiện tại (nonce và anti-passback theo từng kiosk). QR dùng lặp giữa các kiosk vẫn bị
**phát hiện khi đồng bộ** nhờ `attendance-service` gắn cờ `DUPLICATE_QR_NONCE`. Node vì vậy không trở thành điểm hỏng làm dừng cổng.

## Hệ quả

- Đường từ QR tới cổng vẫn chỉ đi trong LAN nhà máy, nên vẫn chạy khi mất WAN.
- Chặn được QR dùng lặp giữa các kiosk ngay tại cổng (khi node còn sống), thay vì chỉ phát hiện sau.
- Thêm một thành phần cần vận hành ở mỗi nhà máy. Nhờ DIP, kiosk chỉ cần đổi cài đặt của `IDeviceKeySource`, `INonceRegistry`
  và `IPresenceTracker`, không sửa `SignedQrValidator` hay `AccessService`.

## Vì sao M2 chỉ thiết kế

Cài node là thêm một ứng dụng và một luồng đồng bộ trong 12 ngày. Nhóm chọn **chấp nhận rủi ro rồi phát hiện khi đồng bộ**
(đã cài: cờ `DUPLICATE_QR_NONCE`), và giữ các interface sẵn để gắn node sau.

## Phương án đã cân nhắc

| Phương án | Đánh giá |
|---|---|
| Không có node, chấp nhận rủi ro và phát hiện khi đồng bộ | **Đang dùng ở M2.** Đơn giản; đổi lại QR dùng lặp chỉ bị phát hiện sau |
| Kiosk gọi trực tiếp nhau (peer-to-peer) | Số kết nối tăng theo bình phương số kiosk; khó xử lý khi một kiosk sập |
| Kiosk hỏi trung tâm cho mỗi lượt quét | Phụ thuộc WAN, phá NFR-01 và Issue 1 |

## Câu hỏi đã trả lời

- *Node sập thì kiosk làm gì?* Quay về chế độ cục bộ như trên, cổng không dừng.
- *Kiosk mất đồng bộ bao lâu thì ngừng tự mở cổng?* 24 giờ (`kiosk.qr.max-key-list-age`), xem ADR-08.

## Dấu vết trong code

- Interface để gắn node: `kiosk-agent/src/main/java/com/tmc/attendance/kiosk/qr/IDeviceKeySource.java`, `INonceRegistry.java`, `IPresenceTracker.java`
- Phát hiện khi đồng bộ: `attendance-service/src/main/java/com/tmc/attendance/service/AttendanceEventListener.java` (`FLAG_DUPLICATE_QR_NONCE`)
