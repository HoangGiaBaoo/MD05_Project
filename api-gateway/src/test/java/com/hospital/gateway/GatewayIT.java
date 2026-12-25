package com.hospital.gateway;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/** Gateway thật, service phía sau là một HttpServer giả ghi lại những gì nó nhận được. */
@Tag("integration")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"JWT_SECRET=" + GatewayIT.SECRET, "management.server.port=0"})
class GatewayIT {
    static final String SECRET = "chi-dung-cho-test-chi-dung-cho-test-32";
    static final List<String> receivedIds = new CopyOnWriteArrayList<>();
    static HttpServer upstream;

    @LocalServerPort int port;
    WebTestClient web;

    @DynamicPropertySource
    static void upstreamUrl(DynamicPropertyRegistry registry) throws IOException {
        upstream = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        upstream.createContext("/", exchange -> {
            String id = exchange.getRequestHeaders().getFirst("X-Correlation-Id");
            receivedIds.add(id);
            exchange.getResponseHeaders().add("X-Correlation-Id", id);   // service thật cũng trả lại header này
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        upstream.start();
        registry.add("spring.cloud.gateway.server.webflux.routes[1].id", () -> "da-chet");
        registry.add("spring.cloud.gateway.server.webflux.routes[1].uri", () -> "http://localhost:1");
        registry.add("spring.cloud.gateway.server.webflux.routes[1].predicates[0]", () -> "Path=/api/v1/da-chet");
        registry.add("spring.cloud.gateway.server.webflux.routes[0].id", () -> "identity");
        registry.add("spring.cloud.gateway.server.webflux.routes[0].uri", () -> "http://localhost:" + upstream.getAddress().getPort());
        registry.add("spring.cloud.gateway.server.webflux.routes[0].predicates[0]", () -> "Path=/api/v1/auth/**,/api/v1/users/**");
    }

    @AfterAll
    static void stop() {
        upstream.stop(0);
    }

    @BeforeEach
    void setUp() {
        web = WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
        receivedIds.clear();
    }

    @Test
    void dangNhapKhongCanTokenConLaiThiCan() {
        web.post().uri("/api/v1/auth/login").exchange().expectStatus().isOk();
        web.get().uri("/api/v1/users/me").exchange().expectStatus().isUnauthorized()
                .expectHeader().exists("X-Correlation-Id").expectBody().jsonPath("$.code").isEqualTo("UNAUTHORIZED");
        web.get().uri("/api/v1/users/me").headers(h -> h.setBearerAuth(token("PATIENT"))).exchange().expectStatus().isOk();
    }

    @Test
    void tokenServiceTuNgoaiVaoBiTuChoi() {
        web.get().uri("/api/v1/users/me").headers(h -> h.setBearerAuth(token("SERVICE"))).exchange().expectStatus().isUnauthorized();
        assertThat(receivedIds).isEmpty();
    }

    @Test
    void internalVaActuatorKhongLoRaNgoai() {
        for (String path : List.of("/internal/doctors", "/actuator/prometheus", "/actuator/health", "/v3/api-docs")) {
            web.get().uri(path).headers(h -> h.setBearerAuth(token("ADMIN"))).exchange().expectStatus().isNotFound()
                    .expectBody().jsonPath("$.code").isEqualTo("RESOURCE_NOT_FOUND");
        }
        assertThat(receivedIds).isEmpty();
    }

    @Test
    void correlationIdDiXuyenSuotVaChiCoMotGiaTri() {
        var kept = web.post().uri("/api/v1/auth/login").header("X-Correlation-Id", "ma-cua-client-01").exchange().returnResult(Void.class);
        assertThat(kept.getResponseHeaders().get("X-Correlation-Id")).containsExactly("ma-cua-client-01");

        var replaced = web.post().uri("/api/v1/auth/login").header("X-Correlation-Id", "sai dinh dang <x>").exchange().returnResult(Void.class);
        String generated = replaced.getResponseHeaders().getFirst("X-Correlation-Id");
        assertThat(generated).matches("[0-9a-f-]{36}");
        assertThat(receivedIds).containsExactly("ma-cua-client-01", generated);
    }

    @Test
    void servicePhiaSauChetThiTra503DocDuoc() {
        web.get().uri("/api/v1/da-chet").headers(h -> h.setBearerAuth(token("PATIENT"))).exchange()
                .expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)
                .expectBody().jsonPath("$.code").isEqualTo("DEPENDENCY_UNAVAILABLE").jsonPath("$.correlationId").isNotEmpty();
    }

    private static String token(String role) {
        try {
            var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), new JWTClaimsSet.Builder().subject("u-1").claim("role", role)
                    .expirationTime(Date.from(Instant.now().plusSeconds(60))).build());
            jwt.sign(new MACSigner(SECRET));
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
