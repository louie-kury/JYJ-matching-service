package com.louiekury.matching.offer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class RedisAcceptGate {

    private static final Logger log = LoggerFactory.getLogger(RedisAcceptGate.class);

    enum Outcome {
        CLAIMED, OWNED, SKIPPED, REJECTED
    }

    private RedisAcceptGate() {
    }

    static Outcome claim(String requestUuid, String vetUuid) {
        String host = System.getenv("REDIS_HOST");
        if (host == null || host.isBlank()) {
            return Outcome.SKIPPED;
        }
        int port = port();
        String key = "matching:accept:" + requestUuid;
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host.trim(), port), 400);
            socket.setSoTimeout(400);
            InputStream in = socket.getInputStream();
            OutputStream out = socket.getOutputStream();
            if (!authenticate(out, in)) {
                return Outcome.SKIPPED;
            }
            write(out, "SET", key, vetUuid, "NX", "EX", "180");
            String set = read(in);
            if (set != null && set.startsWith("+OK")) {
                return Outcome.CLAIMED;
            }
            write(out, "GET", key);
            String holder = read(in);
            if (vetUuid.equalsIgnoreCase(holder)) {
                return Outcome.OWNED;
            }
            return Outcome.REJECTED;
        } catch (Exception exception) {
            log.warn("Redis accept lock skipped");
            return Outcome.SKIPPED;
        }
    }

    static void release(String requestUuid, String vetUuid) {
        String host = System.getenv("REDIS_HOST");
        if (host == null || host.isBlank()) {
            return;
        }
        String key = "matching:accept:" + requestUuid;
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host.trim(), port()), 400);
            socket.setSoTimeout(400);
            InputStream in = socket.getInputStream();
            OutputStream out = socket.getOutputStream();
            if (!authenticate(out, in)) {
                return;
            }
            write(out, "GET", key);
            String holder = read(in);
            if (!vetUuid.equalsIgnoreCase(holder)) {
                return;
            }
            write(out, "DEL", key);
            read(in);
        } catch (Exception exception) {
            log.warn("Redis accept lock release skipped");
        }
    }

    private static int port() {
        String text = System.getenv("REDIS_PORT");
        if (text == null || text.isBlank()) {
            return 6379;
        }
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException exception) {
            return 6379;
        }
    }

    private static boolean authenticate(OutputStream out, InputStream in) throws IOException {
        String password = System.getenv("REDIS_PASSWORD");
        if (password == null || password.isBlank()) {
            return true;
        }
        write(out, "AUTH", password);
        String reply = read(in);
        return reply != null && reply.startsWith("+OK");
    }

    private static void write(OutputStream out, String... parts) throws IOException {
        out.write(("*" + parts.length + "\r\n").getBytes(StandardCharsets.UTF_8));
        for (String part : parts) {
            byte[] value = part.getBytes(StandardCharsets.UTF_8);
            out.write(("$" + value.length + "\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(value);
            out.write("\r\n".getBytes(StandardCharsets.UTF_8));
        }
        out.flush();
    }

    private static String read(InputStream in) throws IOException {
        int prefix = in.read();
        if (prefix < 0) {
            return null;
        }
        if (prefix == '+' || prefix == '-' || prefix == ':') {
            return ((char) prefix) + line(in);
        }
        if (prefix == '$') {
            int length = Integer.parseInt(line(in));
            if (length < 0) {
                return null;
            }
            byte[] body = in.readNBytes(length);
            line(in);
            return new String(body, StandardCharsets.UTF_8);
        }
        return null;
    }

    private static String line(InputStream in) throws IOException {
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        int previous = -1;
        while (true) {
            int current = in.read();
            if (current < 0) {
                break;
            }
            if (previous == '\r' && current == '\n') {
                break;
            }
            if (current != '\r') {
                raw.write(current);
            }
            previous = current;
        }
        return raw.toString(StandardCharsets.UTF_8);
    }
}
