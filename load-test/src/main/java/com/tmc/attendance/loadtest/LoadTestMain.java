package com.tmc.attendance.loadtest;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.tmc.attendance.contracts.QrTokenSigner;
import com.tmc.attendance.contracts.QrToken;

/**
 * Gửi đồng thời N lượt quét tới một kiosk và đo p95.
 *
 * <p>Cách chạy skeleton: {@code mvn -pl load-test -am exec:java -Dexec.args="http://localhost:8082 800 40"}.
 */
public final class LoadTestMain {

    private LoadTestMain() {
    }

    public static void main(String[] args) throws Exception {
        String kioskUrl = args.length > 0 ? args[0] : "http://localhost:8082";
        int total = args.length > 1 ? parsePositive(args[1], "Số lượt") : 800;
        int concurrency = args.length > 2 ? parsePositive(args[2], "Độ đồng thời") : 40;

        RunResult result = run(kioskUrl, total, concurrency);
        System.out.printf(
                "Gửi %d lượt, độ đồng thời %d, %d HTTP 200, %d lỗi, p95 = %d ms%n",
                total, concurrency, result.ok(), result.failed(), result.p95());
    }

    public static RunResult run(String kioskUrl, int total, int concurrency) throws Exception {
        if (kioskUrl == null || kioskUrl.isBlank()) {
            throw new IllegalArgumentException("URL kiosk không được rỗng");
        }
        parsePositive(Integer.toString(total), "Số lượt");
        parsePositive(Integer.toString(concurrency), "Độ đồng thời");

        HttpClient client = HttpClient.newHttpClient();
        PrivateKey signingKey = loadSigningKey();
        String deviceId = System.getenv().getOrDefault("LOAD_TEST_DEVICE_ID", "load-device");
        ExecutorService executor = Executors.newFixedThreadPool(concurrency);
        List<Future<Sample>> futures = new ArrayList<>(total);

        try {
            for (int i = 0; i < total; i++) {
                final int index = i;
                futures.add(executor.submit(() -> sendOnce(client, kioskUrl, signingKey, deviceId, index)));
            }

            List<Long> latencies = new ArrayList<>(total);
            int ok = 0;
            int failed = 0;
            for (Future<Sample> future : futures) {
                try {
                    Sample sample = future.get();
                    latencies.add(sample.latencyMs());
                    if (sample.success()) {
                        ok++;
                    } else {
                        failed++;
                    }
                } catch (ExecutionException e) {
                    failed++;
                }
            }
            return new RunResult(ok, failed, percentile(latencies, 95));
        } finally {
            executor.shutdownNow();
        }
    }

    static Sample sendOnce(HttpClient client, String kioskUrl, PrivateKey signingKey,
                           String deviceId, int index) throws Exception {
        String token;
        if (signingKey != null) {
            long now = System.currentTimeMillis() / 1000;
            QrToken qr = QrTokenSigner.sign(
                    signingKey,
                    deviceId,
                    now,
                    QrTokenSigner.randomNonce());
            token = qr.encode();
        } else {
            token = "EMP:E%04d".formatted(index);
        }

        String body = "{\"token\":\"%s\",\"direction\":\"IN\"}".formatted(token);
        HttpRequest request = HttpRequest.newBuilder(URI.create(kioskUrl + "/api/scan"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        long start = System.nanoTime();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        long latency = (System.nanoTime() - start) / 1_000_000;
        return new Sample(response.statusCode() == 200, latency);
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

    private static PrivateKey loadSigningKey() throws Exception {
        String path = System.getenv("LOAD_TEST_PRIVATE_KEY_PEM");
        if (path == null || path.isBlank()) {
            return null;
        }
        String pem = Files.readString(Path.of(path), StandardCharsets.UTF_8)
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        byte[] der = Base64.getMimeDecoder().decode(pem);
        return KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(der));
    }

    private static int parsePositive(String raw, String label) {
        int value = Integer.parseInt(raw);
        if (value <= 0) {
            throw new IllegalArgumentException(label + " phải lớn hơn 0");
        }
        return value;
    }

    public record RunResult(int ok, int failed, long p95) {
    }

    record Sample(boolean success, long latencyMs) {
    }
}
