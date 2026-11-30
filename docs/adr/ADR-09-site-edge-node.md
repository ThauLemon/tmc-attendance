# ADR-09: Site Edge Node mỗi nhà máy (chỉ thiết kế ở M2)

- **Trạng thái:** Proposed (Chỉ thiết kế kiến trúc ở M2, không triển khai code ở M2)
- **Ngày:** 2026-11-30
- **Phụ trách:** Nguyễn Hoàng Anh
- **Quan hệ ADR:** Bổ sung ADR-02 (xử lý tại kiosk) và ADR-04 (store-and-forward qua hàng đợi)

## 1. Bối cảnh

Theo ADR-02 và ADR-04, mỗi `kiosk-agent` tự xác thực mã QR, ghi bản ghi vào SQLite cục bộ trước khi mở cổng, rồi đẩy lên trung tâm qua RabbitMQ. Với [ADR-08](ADR-08-qr-gan-thiet-bi.md), mã QR có hiệu lực 15 giây.

Khi một nhà máy có nhiều cổng/làn quét (`kiosk-1`, `kiosk-2`, ...) bị mất kết nối WAN ra trung tâm nhưng mạng LAN nội bộ vẫn thông suốt, xuất hiện hai hạn chế:
1. **Lỗ hổng quét lặp liên-kiosk khi mất WAN (Issue 2):** Hai người có thể quét cùng một mã QR (cùng `nonce`) tại `kiosk-1` và `kiosk-2` trong vòng 15 giây mà cả hai kiosk đều chấp nhận vì không chia sẻ trạng thái `nonce`/anti-passback.
2. **Phân phối dữ liệu tham chiếu và đồng bộ bị phân mảnh:** Nếu nhà máy có 10–20 kiosk, mỗi kiosk đều tự mở kết nối WAN để kéo danh sách `DeviceKey` từ `identity-service` và đẩy dữ liệu trực tiếp lên RabbitMQ trung tâm.

## 2. Quyết định

1. **Đề xuất thành phần kiến trúc `Site Edge Node` cho mỗi nhà máy (`siteId`) ở giai đoạn sản xuất (không code ở M2):**
   - Đặt một nút biên (*Site Edge Node*) ngay trong mạng LAN nhà máy làm trung gian nhẹ giữa các `kiosk-agent` và cụm dịch vụ trung tâm.
   - Ba trách nhiệm chính của Site Edge Node:
     - **Chia sẻ trạng thái nóng trong LAN:** Lưu tập `nonce` đã tiêu thụ (TTL ≥ 30 giây) và trạng thái *anti-passback* gần nhất theo `employeeId` cho toàn bộ kiosk thuộc cùng `siteId` (ví dụ dùng Redis/Valkey hoặc dịch vụ in-memory có persistence nhẹ trong LAN).
     - **Bộ đệm khóa thiết bị cấp nhà máy:** Kéo danh sách `DeviceKey` từ `identity-service` về một điểm duy nhất rồi phục vụ lại cho các kiosk trong LAN.
     - **Trạm gom store-and-forward cấp nhà máy:** Có thể đóng vai trò broker/relay cục bộ để gom lưu lượng đồng bộ khi WAN chập chờn.
2. **Chế độ suy giảm an toàn (*graceful degradation*):**
   - Kiosk **không được phụ thuộc cứng** vào Site Edge Node. Nếu Site Edge Node gặp sự cố hoặc timeout nội bộ (ví dụ > 100 ms), `kiosk-agent` lập tức rơi về kiểm tra `nonce` cục bộ và vẫn ghi SQLite + mở cổng để bảo đảm thông suốt giờ cao điểm.
3. **Giải pháp thay thế trong phạm vi M2 (đã triển khai):**
   - Không dựng Site Edge Node trong M2 để giữ phạm vi triển khai gọn và kiểm chứng được end-to-end.
   - Đánh đổi được chấp nhận có kiểm soát: khi hai kiosk quét trùng `nonce` lúc mất WAN, sau khi WAN phục hồi và dữ liệu đồng bộ về `attendance-service`, consumer hậu kiểm phát hiện cùng `nonce` xuất hiện ở nhiều `transaction_id` và **tự động gắn cờ `DUPLICATE_QR_NONCE`** để `GUARD`/`HR` tra cứu qua `/api/attendance/flagged` (bảo vệ bằng RBAC `ATTENDANCE_REVIEW_FLAGGED`).

## 3. Hệ quả

### Tích cực
- **Chặn gian lận liên-kiosk ngay cả khi mất WAN** ở kiến trúc đích, đồng thời không vi phạm mục tiêu độ trễ quét tại cổng nhờ giao tiếp LAN (< 5–10 ms).
- **Giảm kết nối WAN và dễ mở rộng theo nhiều nhà máy:** Mỗi nhà máy chỉ cần đồng bộ khóa thiết bị qua 1 điểm trung gian.
- **Giữ phạm vi M2 tinh gọn:** Tách bạch giữa quyết định thiết kế dài hạn (Site Edge Node) và cơ chế bù đắp thực thi ngay trong M2 (hậu kiểm gắn cờ `DUPLICATE_QR_NONCE`).

### Đánh đổi và biện pháp giảm thiểu
- **Thêm thành phần vận hành tại mỗi nhà máy:** Cần giám sát sức khỏe Site Edge Node và có tài liệu vận hành.
- **Nguy cơ điểm lỗi đơn (*Single Point of Failure*) trong nhà máy:** Giảm thiểu bằng cơ chế *fail-open* có kiểm soát về SQLite cục bộ của từng kiosk kết hợp hậu kiểm tại trung tâm.
- **Trong M2 vẫn có độ trễ phát hiện quét lặp khi mất WAN:** Được ghi nhận minh bạch là đánh đổi có chủ đích và kiểm chứng bằng demo 2 kiosk (`kiosk-1`, `kiosk-2`) trong `infra/docker-compose.yml`.

## 4. Phương án đã cân nhắc

| Phương án | Ưu điểm | Nhược điểm | Kết luận |
|---|---|---|---|
| **1. Kiosk hoàn toàn độc lập + chỉ hậu kiểm ở trung tâm** | Hạ tầng đơn giản nhất, không thêm node tại nhà máy | Không chặn được gian lận tức thời tại cổng khi mất WAN | Dùng làm giải pháp thực thi ở M2 |
| **2. Kiosk giao tiếp ngang hàng (P2P) trong LAN** | Không cần máy chủ trung gian | Quản lý cấu hình/khám phá nút phức tạp $O(N^2)$, khó xử lý đồng thuận khi có nhiều làn | Loại |
| **3. Site Edge Node mỗi nhà máy + fallback về kiosk cục bộ** | Chặn lặp liên-kiosk trong LAN, gom phân phối khóa, vẫn an toàn khi edge node sập | Tốn thêm 1 dịch vụ vận hành tại mỗi nhà máy | **Chọn cho kiến trúc đích (chỉ thiết kế ở M2)** |

## 5. Liên kết mã nguồn và kiểm chứng M2

- `infra/docker-compose.yml`: chạy song song `kiosk-1` (cổng `8082`) và `kiosk-2` (cổng `8083`) thuộc cùng `site-01` để demo quét trùng QR.
- `attendance-service/`: cơ chế hậu kiểm gắn cờ `DUPLICATE_QR_NONCE` và API `/api/attendance/flagged` (bảo vệ bởi RBAC `Permission.ATTENDANCE_REVIEW_FLAGGED` trong `audit-lib`).
- `contracts/`: `IAttendancePublisher` cho phép sau này chuyển đích gửi từ RabbitMQ trung tâm sang Site Edge Node mà không sửa `AttendanceSyncWorker` (OCP/DIP).
