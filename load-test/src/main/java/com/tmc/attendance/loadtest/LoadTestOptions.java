package com.tmc.attendance.loadtest;

/**
 * Tham số load test. Cú pháp: {@code --kiosk URL --identity URL --scans N --concurrency N --devices N
 * --pin PIN --first-employee N --out FILE}. Vẫn nhận cú pháp cũ {@code <kiosk-url> <scans> <concurrency>}.
 */
public record LoadTestOptions(
        String kioskUrl,
        String identityUrl,
        int scans,
        int concurrency,
        int devices,
        String pin,
        int firstEmployee,
        String outFile) {

    public static LoadTestOptions parse(String[] args) {
        String kiosk = "http://localhost:8082";
        String identity = "http://localhost:8081";
        int scans = 800;
        int concurrency = 40;
        int devices = 200;
        String pin = "123456";
        int firstEmployee = 1;
        String out = null;

        if (args.length > 0 && !args[0].startsWith("--")) {
            kiosk = args[0];
            scans = args.length > 1 ? positive(args[1], "scans") : scans;
            concurrency = args.length > 2 ? positive(args[2], "concurrency") : concurrency;
        } else {
            for (int i = 0; i < args.length; i++) {
                String name = args[i];
                if (i + 1 >= args.length) {
                    throw new IllegalArgumentException("Thiếu giá trị cho " + name);
                }
                String value = args[++i];
                switch (name) {
                    case "--kiosk" -> kiosk = value;
                    case "--identity" -> identity = value;
                    case "--scans" -> scans = positive(value, name);
                    case "--concurrency" -> concurrency = positive(value, name);
                    case "--devices" -> devices = positive(value, name);
                    case "--pin" -> pin = value;
                    case "--first-employee" -> firstEmployee = positive(value, name);
                    case "--out" -> out = value;
                    default -> throw new IllegalArgumentException("Tham số không hỗ trợ: " + name);
                }
            }
        }
        return new LoadTestOptions(stripSlash(kiosk), stripSlash(identity), scans, concurrency,
                Math.min(devices, scans), pin, firstEmployee, out);
    }

    private static int positive(String raw, String label) {
        int value = Integer.parseInt(raw);
        if (value <= 0) {
            throw new IllegalArgumentException(label + " phải lớn hơn 0");
        }
        return value;
    }

    private static String stripSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
