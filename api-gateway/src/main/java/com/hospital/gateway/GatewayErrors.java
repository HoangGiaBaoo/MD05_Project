package com.hospital.gateway;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebExceptionHandler;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

/** Lỗi phát sinh ngay tại gateway cũng trả đúng cấu trúc ApiResponse, để web chỉ phải hiểu một kiểu lỗi. */
@Component
@Order(-2)   // trước bộ xử lý lỗi mặc định của Spring Boot (-1)
class GatewayErrors implements WebExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GatewayErrors.class);

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable error) {
        if (exchange.getResponse().isCommitted()) return Mono.error(error);
        if (error instanceof ResponseStatusException e && e.getStatusCode().value() == 404) {
            return write(exchange, HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Không tìm thấy");
        }
        // Còn lại gần như luôn là service bên trong chết hoặc trả lời quá chậm.
        log.warn("Upstream unavailable path={} correlationId={}: {}", exchange.getRequest().getPath().value(),
                exchange.getAttributes().get(CorrelationIdFilter.ATTRIBUTE), error.toString());
        return write(exchange, HttpStatus.SERVICE_UNAVAILABLE, "DEPENDENCY_UNAVAILABLE",
                "Chức năng này tạm thời gián đoạn, vui lòng thử lại sau ít phút");
    }

    static Mono<Void> write(ServerWebExchange exchange, HttpStatus status, String code, String message) {
        // Ghép chuỗi được vì cả ba giá trị đều do ta đặt hoặc đã lọc còn [A-Za-z0-9-].
        String body = "{\"code\":\"%s\",\"message\":\"%s\",\"correlationId\":\"%s\"}"
                .formatted(code, message, exchange.getAttribute(CorrelationIdFilter.ATTRIBUTE));
        var response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        return response.writeWith(Mono.fromSupplier(() -> response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8))));
    }
}
