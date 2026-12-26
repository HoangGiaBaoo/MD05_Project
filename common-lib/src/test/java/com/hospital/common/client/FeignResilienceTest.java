package com.hospital.common.client;

import com.hospital.common.security.JwtIssuer;
import com.hospital.common.web.CoreConfig;
import com.hospital.common.web.CorrelationIdFilter;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.springboot.bulkhead.autoconfigure.BulkheadAutoConfiguration;
import io.github.resilience4j.springboot.circuitbreaker.autoconfigure.CircuitBreakerAutoConfiguration;
import io.github.resilience4j.springboot.timelimiter.autoconfigure.TimeLimiterAutoConfiguration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.http.converter.autoconfigure.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JAutoConfiguration;
import org.springframework.cloud.client.circuitbreaker.NoFallbackAvailableException;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.cloud.openfeign.FeignAutoConfiguration;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.IntUnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Dùng đúng cấu hình chạy thật (hospital-common.yml); service phía sau là một HttpServer giả, không cần database. */
@SpringBootTest(classes = FeignResilienceTest.App.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)   // mạch ngắt ở test này không được ảnh hưởng test sau
class FeignResilienceTest {
    @FeignClient(name = "demo-dependency", url = "${demo.url}", dismiss404 = true)
    interface DemoClient {
        record Item(String id) {}

        @GetMapping("/internal/items/{id}")
        Optional<Item> find(@PathVariable String id);

        @PostMapping("/internal/items")
        Item create();
    }

    @Configuration
    @EnableFeignClients(clients = DemoClient.class)
    @Import({FeignHeaders.class, FeignResilience.class, JwtIssuer.class, CoreConfig.class})
    @ImportAutoConfiguration({FeignAutoConfiguration.class, Resilience4JAutoConfiguration.class, BulkheadAutoConfiguration.class,
            CircuitBreakerAutoConfiguration.class, TimeLimiterAutoConfiguration.class,
            JacksonAutoConfiguration.class, HttpMessageConvertersAutoConfiguration.class})
    static class App {}

    static final List<HttpExchange> calls = new CopyOnWriteArrayList<>();
    static volatile IntUnaryOperator statusOfCall;   // lần gọi thứ mấy → mã trả về
    static volatile long delayMs;
    static HttpServer server;

    @Autowired DemoClient client;

    @DynamicPropertySource
    static void url(DynamicPropertyRegistry registry) throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            calls.add(exchange);
            int status = statusOfCall.applyAsInt(calls.size());
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] body = "{\"id\":\"i-1\",\"truongLa\":1}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        registry.add("demo.url", () -> "http://localhost:" + server.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        server.stop(0);
    }

    @BeforeEach
    void reset() {
        calls.clear();
        delayMs = 0;
        statusOfCall = n -> 200;
    }

    @Test
    void mangTheoMaTruyVetVaTokenService() {
        MDC.put(CorrelationIdFilter.MDC_KEY, "ma-truy-vet-01");
        try {
            assertThat(client.find("i-1")).contains(new DemoClient.Item("i-1"));
        } finally {
            MDC.clear();
        }
        var headers = calls.getFirst().getRequestHeaders();
        assertThat(headers.getFirst(CorrelationIdFilter.HEADER)).isEqualTo("ma-truy-vet-01");
        assertThat(headers.getFirst("Authorization")).startsWith("Bearer ");
    }

    @Test
    void loi5xxThoangQuaThiThuLaiVaThanhCong() {
        statusOfCall = n -> n < 3 ? 503 : 200;
        assertThat(client.find("i-1")).isPresent();
        assertThat(calls).hasSize(3);
    }

    /** Mặc định của Spring Cloud cắt ở 1 giây, sớm hơn read-timeout 2 giây đã cấu hình. */
    @Test
    void traLoiSauMotGiayRuoiVanDuoc() {
        delayMs = 1500;
        assertThat(client.find("i-1")).isPresent();
        assertThat(calls).hasSize(1);
    }

    @Test
    void lenhGhiKhongBaoGioThuLai() {
        statusOfCall = n -> 503;
        assertThatThrownBy(() -> client.create()).isInstanceOf(NoFallbackAvailableException.class);
        assertThat(calls).hasSize(1);
    }

    @Test
    void khongTimThayLaCauTraLoiChuKhongPhaiSuCo() {
        statusOfCall = n -> 404;
        for (int i = 0; i < 20; i++) assertThat(client.find("khong-co")).isEmpty();

        statusOfCall = n -> 200;
        assertThat(client.find("i-1")).as("404 nhiều lần không được làm ngắt mạch").isPresent();
    }

    @Test
    void hongLienTiepThiNgatMachVaKhongGoiNua() {
        statusOfCall = n -> 503;
        for (int i = 0; i < 5; i++) assertThatThrownBy(() -> client.find("i-1")).isInstanceOf(NoFallbackAvailableException.class);
        assertThat(calls).hasSize(15);   // 5 lượt x 3 lần gọi

        assertThatThrownBy(() -> client.find("i-1")).hasCauseInstanceOf(CallNotPermittedException.class);
        assertThat(calls).as("mạch ngắt thì trả lời ngay, không gọi nữa").hasSize(15);
    }
}
