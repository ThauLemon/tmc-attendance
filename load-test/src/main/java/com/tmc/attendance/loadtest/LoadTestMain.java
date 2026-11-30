package com.tmc.attendance.loadtest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tmc.attendance.contracts.QrTokenSigner;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Load test NFR-01 (phản hồi kiosk ≤ 2 giây lúc cao điểm, ~800 lượt mỗi nhà máy).
 *
 * <ol>
 *   <li>Chuẩn bị: đăng nhập N nhân viên demo, tạo cặp khóa EC P-256 và đăng ký thiết bị với identity-service
 *       giống hệt điện thoại thật; yêu cầu kiosk tải lại danh sách khóa.</li>
 *   <li>Đo: gửi tổng số lượt quét song song. Mỗi thiết bị quét tuần tự, xen kẽ IN/OUT, mỗi lượt ký token mới
 *       ngay trước khi gửi (token chỉ sống 15 giây nên không tạo sẵn được).</li>
 *   <li>Chỉ lượt CONFIRMED tính là thành công; lượt REJECTED được thống kê theo lý do.</li>
 * </ol>
 *
 * 800 lượt trong 30 phút thực tế được nén lại thành vài giây, nên đây là kiểm tra khắt khe hơn tải thật.
 */
public final class LoadTestMain {

    static final long NFR_01_LIMIT_MS = 2_000;
    private static final ObjectMapper JSON = new ObjectMapper();

    private LoadTestMain() {
    }

    public static void main(String[] args) throws Exception {
        LoadTestOptions options = LoadTestOptions.parse(args);
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

        System.out.printf("Chuẩn bị %d thiết bị (nhân viên E%04d..)...%n", options.devices(), options.firstEmployee());
        List<VirtualPhone> phones = registerPhones(client, options);
        waitForKioskKeys(client, options.kioskUrl(), phones.size());

        System.out.printf("Gửi %d lượt quét tới %s, độ đồng thời %d...%n",
                options.scans(), options.kioskUrl(), options.concurrency());
        RunResult result = run(client, options, phones);
        String report = result.report(options);
        System.out.println(report);
        if (options.outFile() != null) {
            Files.writeString(Path.of(options.outFile()), report, StandardCharsets.UTF_8);
            System.out.println("Đã ghi kết quả vào " + options.outFile());
        }
    }

    // ---------- Chuẩn bị ----------

    /** Một điện thoại giả lập: có khóa riêng của mình và tự ký token như employee-qr-web. */
    record VirtualPhone(String employeeId, String deviceId, KeyPair keys) {

        String freshToken() {
            return QrTokenSigner.sign(keys.getPrivate(), deviceId, Instant.now().getEpochSecond(),
                    QrTokenSigner.randomNonce()).encode();
        }
    }

    static List<VirtualPhone> registerPhones(HttpClient client, LoadTestOptions options) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(options.concurrency(), 16));
        try {
            List<Future<VirtualPhone>> futures = new ArrayList<>();
            for (int i = 0; i < options.devices(); i++) {
                String employeeId = "E%04d".formatted(options.firstEmployee() + i);
                futures.add(pool.submit(() -> registerPhone(client, options, employeeId)));
            }
            List<VirtualPhone> phones = new ArrayList<>();
            for (Future<VirtualPhone> f : futures) {
                phones.add(f.get());
            }
            return phones;
        } finally {
            pool.shutdownNow();
        }
    }

    private static VirtualPhone registerPhone(HttpClient client, LoadTestOptions options, String employeeId)
            throws Exception {
        JsonNode login = postJson(client, options.identityUrl() + "/api/auth/login", null,
                Map.of("username", employeeId, "password", options.pin()));
        KeyPairGenerator gen = KeyPairGenerator.getInstance("EC");
        gen.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair keys = gen.generateKeyPair();
        JsonNode device = postJson(client, options.identityUrl() + "/api/devices", login.get("token").asText(),
                Map.of("publicKeySpkiBase64", Base64.getEncoder().encodeToString(keys.getPublic().getEncoded()),
                        "deviceName", "load-test"));
        return new VirtualPhone(employeeId, device.get("deviceId").asText(), keys);
    }

    private static void waitForKioskKeys(HttpClient client, String kioskUrl, int expected) throws Exception {
        Instant deadline = Instant.now().plusSeconds(60);
        while (Instant.now().isBefore(deadline)) {
            JsonNode status = postJson(client, kioskUrl + "/api/device-keys/refresh", null, Map.of());
            int count = status.get("deviceCount").asInt();
            if (count >= expected) {
                System.out.printf("Kiosk đã có %d khóa thiết bị.%n", count);
                return;
            }
            Thread.sleep(1_000);
        }
        throw new IllegalStateException("Kiosk chưa nhận đủ khóa thiết bị sau 60 giây; kiểm tra identity-service");
    }

    // ---------- Đo ----------

    record Sample(long latencyMs, String status, String reason) {

        boolean confirmed() {
            return "CONFIRMED".equals(status);
        }
    }

    static RunResult run(HttpClient client, LoadTestOptions options, List<VirtualPhone> phones) throws Exception {
        int[] perPhone = distribute(options.scans(), phones.size());
        ExecutorService pool = Executors.newFixedThreadPool(options.concurrency());
        long started = System.nanoTime();
        try {
            List<Future<List<Sample>>> futures = new ArrayList<>();
            for (int i = 0; i < phones.size(); i++) {
                VirtualPhone phone = phones.get(i);
                int count = perPhone[i];
                futures.add(pool.submit(() -> scanSequence(client, options.kioskUrl(), phone, count)));
            }
            List<Sample> samples = new ArrayList<>();
            int transportErrors = 0;
            for (Future<List<Sample>> f : futures) {
                try {
                    samples.addAll(f.get());
                } catch (java.util.concurrent.ExecutionException e) {
                    transportErrors++;
                }
            }
            return new RunResult(samples, transportErrors, (System.nanoTime() - started) / 1_000_000);
        } finally {
            pool.shutdownNow();
        }
    }

    /** Một nhân viên quét liên tiếp IN, OUT, IN... Nếu kiosk còn nhớ trạng thái từ lần chạy trước thì đảo chiều. */
    private static List<Sample> scanSequence(HttpClient client, String kioskUrl, VirtualPhone phone, int count)
            throws Exception {
        List<Sample> samples = new ArrayList<>(count);
        String direction = "IN";
        for (int k = 0; k < count; k++) {
            Sample sample = scan(client, kioskUrl, phone, direction);
            if (!sample.confirmed() && sample.reason() != null && sample.reason().startsWith("Anti-passback")) {
                direction = opposite(direction);
                sample = scan(client, kioskUrl, phone, direction);
            }
            samples.add(sample);
            direction = opposite(direction);
        }
        return samples;
    }

    private static Sample scan(HttpClient client, String kioskUrl, VirtualPhone phone, String direction)
            throws Exception {
        String body = JSON.writeValueAsString(Map.of("token", phone.freshToken(), "direction", direction));
        HttpRequest request = HttpRequest.newBuilder(URI.create(kioskUrl + "/api/scan"))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        long start = System.nanoTime();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        long latency = (System.nanoTime() - start) / 1_000_000;
        if (response.statusCode() != 200) {
            return new Sample(latency, "HTTP_" + response.statusCode(), null);
        }
        JsonNode json = JSON.readTree(response.body());
        String status = json.hasNonNull("status") ? json.get("status").asText() : "REJECTED";
        String reason = json.hasNonNull("reason") ? json.get("reason").asText() : null;
        return new Sample(latency, status, reason);
    }

    // ---------- Kết quả ----------

    record RunResult(List<Sample> samples, int transportErrors, long durationMs) {

        long confirmed() {
            return samples.stream().filter(Sample::confirmed).count();
        }

        Map<String, Long> notConfirmedByReason() {
            Map<String, Long> counts = new TreeMap<>();
            samples.stream().filter(s -> !s.confirmed())
                    .forEach(s -> counts.merge(s.reason() != null ? s.reason() : s.status(), 1L, Long::sum));
            return counts;
        }

        String report(LoadTestOptions options) {
            List<Long> latencies = samples.stream().map(Sample::latencyMs).toList();
            long p95 = percentile(latencies, 95);
            StringBuilder sb = new StringBuilder();
            sb.append("# Kết quả load test NFR-01\n\n");
            sb.append("| Chỉ số | Giá trị |\n|---|---|\n");
            sb.append("| Kiosk | ").append(options.kioskUrl()).append(" |\n");
            sb.append("| Số lượt gửi | ").append(samples.size()).append(" |\n");
            sb.append("| Số thiết bị | ").append(options.devices()).append(" |\n");
            sb.append("| Độ đồng thời | ").append(options.concurrency()).append(" |\n");
            sb.append("| CONFIRMED | ").append(confirmed()).append(" |\n");
            sb.append("| Lỗi kết nối | ").append(transportErrors).append(" |\n");
            sb.append("| Thời gian chạy | ").append(durationMs).append(" ms |\n");
            sb.append("| Thông lượng | ").append(durationMs == 0 ? 0 : samples.size() * 1000L / durationMs)
                    .append(" lượt/giây |\n");
            sb.append("| p50 | ").append(percentile(latencies, 50)).append(" ms |\n");
            sb.append("| p95 | ").append(p95).append(" ms |\n");
            sb.append("| p99 | ").append(percentile(latencies, 99)).append(" ms |\n");
            long max = latencies.isEmpty() ? 0L : Collections.max(latencies);
            sb.append("| max | ").append(max).append(" ms |\n");
            sb.append("\nNFR-01 (p95 ≤ ").append(NFR_01_LIMIT_MS).append(" ms): ")
                    .append(p95 <= NFR_01_LIMIT_MS && transportErrors == 0 ? "ĐẠT" : "KHÔNG ĐẠT").append('\n');
            Map<String, Long> rejected = notConfirmedByReason();
            if (!rejected.isEmpty()) {
                sb.append("\nLượt không CONFIRMED theo lý do:\n");
                rejected.forEach((reason, n) -> sb.append("- ").append(reason).append(": ").append(n).append('\n'));
            }
            return sb.toString();
        }
    }

    static long percentile(List<Long> values, int percentile) {
        if (values.isEmpty()) {
            return 0;
        }
        List<Long> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int rank = (int) Math.ceil(percentile / 100.0 * sorted.size()) - 1;
        return sorted.get(Math.max(0, rank));
    }

    /** Chia đều tổng số lượt cho các thiết bị; phần dư dồn cho các thiết bị đầu. */
    static int[] distribute(int total, int buckets) {
        int[] result = new int[buckets];
        for (int i = 0; i < buckets; i++) {
            result[i] = total / buckets + (i < total % buckets ? 1 : 0);
        }
        return result;
    }

    private static String opposite(String direction) {
        return "IN".equals(direction) ? "OUT" : "IN";
    }

    private static JsonNode postJson(HttpClient client, String url, String bearer, Object body)
            throws IOException, InterruptedException {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
        if (bearer != null) {
            builder.header("Authorization", "Bearer " + bearer);
        }
        HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            throw new IllegalStateException(url + " trả HTTP " + response.statusCode() + ": " + response.body());
        }
        return JSON.readTree(response.body());
    }
}
