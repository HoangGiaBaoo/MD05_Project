package com.hospital.test;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

/** Service khác, giả bằng HttpServer có sẵn của JDK: Feign client chạy thật từ đường dẫn tới 404, 503. */
public class FakeService {
    private final Map<String, String> answers = new ConcurrentHashMap<>();
    private final HttpServer server;
    private volatile boolean down;
    private volatile String lastAuthorization;
    private volatile String lastQuery;
    private volatile int callsWhileDown;

    public FakeService() {
        try {
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", exchange -> {
            lastAuthorization = exchange.getRequestHeaders().getFirst("Authorization");
            lastQuery = String.valueOf(exchange.getRequestURI().getQuery());
            String path = exchange.getRequestURI().getPath();
            String body = answers.getOrDefault(path + "?" + lastQuery, answers.get(path));
            byte[] bytes = String.valueOf(body).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            if (down) callsWhileDown++;
            exchange.sendResponseHeaders(down ? 503 : body == null ? 404 : 200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    public String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    public void answer(String path, String json) {
        answers.put(path, json);
    }

    /** Chỉ trả lời khi đúng cả tham số; sai tham số là 404. */
    public void answer(String path, String query, String json) {
        answers.put(path + "?" + query, json);
    }

    public void down(boolean value) {
        callsWhileDown = 0;
        down = value;
    }

    public int callsWhileDown() {
        return callsWhileDown;
    }

    public String lastQuery() {
        return lastQuery;
    }

    public String lastAuthorization() {
        return lastAuthorization;
    }
}
