package com.hospital.common.security;

import com.hospital.common.client.FeignHeaders;
import com.hospital.common.web.CorrelationIdFilter;
import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtIssuerTest {
    static final String SECRET = "chi-dung-cho-test-chi-dung-cho-test-32";
    final JwtDecoder decoder = new SecurityConfig().jwtDecoder(SECRET);

    @Test
    void tokenTuKyThiTuDocDuoc() {
        var token = new JwtIssuer(SECRET, Clock.systemUTC()).issue("user-1", "PATIENT", Duration.ofHours(2));

        var jwt = decoder.decode(token.value());
        assertThat(jwt.getSubject()).isEqualTo("user-1");
        assertThat(jwt.getClaimAsString("role")).isEqualTo("PATIENT");
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofHours(2));
    }

    @Test
    void tokenHetHanHoacKyBangKhoaKhacThiBiTuChoi() {
        var threeHoursAgo = Clock.fixed(Instant.now().minus(Duration.ofHours(3)), ZoneOffset.UTC);
        var expired = new JwtIssuer(SECRET, threeHoursAgo).issue("user-1", "PATIENT", Duration.ofHours(2));
        var forged = new JwtIssuer("mot-khoa-khac-hoan-toan-mot-khoa-khac", Clock.systemUTC()).issue("user-1", "ADMIN", Duration.ofHours(2));

        assertThatThrownBy(() -> decoder.decode(expired.value())).isInstanceOf(BadJwtException.class);
        assertThatThrownBy(() -> decoder.decode(forged.value())).isInstanceOf(BadJwtException.class);
    }

    @Test
    void khoaNganHon32ByteThiKhongKhoiDong() {
        assertThatThrownBy(() -> new JwtIssuer("ngan-qua", Clock.systemUTC())).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void goiNoiBoMangTokenServiceVaCorrelationId() {
        RequestInterceptor interceptor = ReflectionTestUtils.invokeMethod(new FeignHeaders(), "internalCallHeaders",
                new JwtIssuer(SECRET, Clock.systemUTC()), "examination-service");
        var template = new RequestTemplate();
        MDC.put(CorrelationIdFilter.MDC_KEY, "ma-truy-vet-01");
        try {
            interceptor.apply(template);
        } finally {
            MDC.clear();
        }

        assertThat(template.headers().get(CorrelationIdFilter.HEADER)).containsExactly("ma-truy-vet-01");
        var jwt = decoder.decode(template.headers().get("Authorization").iterator().next().substring("Bearer ".length()));
        assertThat(jwt.getClaimAsString("role")).isEqualTo("SERVICE");
        assertThat(jwt.getSubject()).isEqualTo("examination-service");
    }
}
