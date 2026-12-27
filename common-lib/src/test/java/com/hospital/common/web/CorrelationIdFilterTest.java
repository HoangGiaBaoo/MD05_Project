package com.hospital.common.web;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class CorrelationIdFilterTest {
    private final Logger access = (Logger) LoggerFactory.getLogger("access");
    private final ListAppender<ILoggingEvent> lines = new ListAppender<>();

    @BeforeEach
    void nghe() {
        lines.start();
        access.addAppender(lines);
    }

    @AfterEach
    void thoi() {
        access.detachAppender(lines);
    }

    @Test
    void ghiMotDongKemMaCuaGatewayVaKhongLoTuKhoaTimKiem() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/patients");
        request.setQueryString("keyword=0900000001");
        request.addHeader("X-Correlation-Id", "ma-truy-vet-0001");
        var response = call(request);

        assertThat(response.getHeader("X-Correlation-Id")).isEqualTo("ma-truy-vet-0001");
        assertThat(lines.list).hasSize(1);
        assertThat(lines.list.getFirst().getMDCPropertyMap()).containsEntry("correlationId", "ma-truy-vet-0001");
        assertThat(lines.list.getFirst().getFormattedMessage()).startsWith("GET /api/v1/patients status=200").doesNotContain("0900000001");
    }

    @Test
    void healthcheckVaPrometheusKhongLamDayLog() throws Exception {
        call(new MockHttpServletRequest("GET", "/actuator/prometheus"));
        assertThat(lines.list).isEmpty();
    }

    @Test
    void maLaDinhDangThiBiThayDeKhongAiChenDuocNoiDungVaoLog() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/doctors");
        request.addHeader("X-Correlation-Id", "abc\n{\"log\":\"gia\"}");
        assertThat(call(request).getHeader("X-Correlation-Id")).matches("[0-9a-f-]{36}");
    }

    private static MockHttpServletResponse call(MockHttpServletRequest request) throws Exception {
        var response = new MockHttpServletResponse();
        new CorrelationIdFilter().doFilter(request, response, new MockFilterChain());
        return response;
    }
}
