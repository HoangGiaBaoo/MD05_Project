package com.hospital.gateway;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.UUID;

/**
 * Mã truy vết sinh ở đây rồi đi theo request qua mọi service. Là WebFilter chứ không phải GlobalFilter: GlobalFilter chỉ
 * chạy khi đã khớp route, nên 401 và 404 sẽ không có mã.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class CorrelationIdFilter implements WebFilter {
    static final String HEADER = "X-Correlation-Id";
    static final String ATTRIBUTE = "correlationId";
    private static final Logger log = LoggerFactory.getLogger("access");

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String given = exchange.getRequest().getHeaders().getFirst(HEADER);
        // Mã lạ định dạng thì bỏ: nó sẽ được ghi vào log, không cho người ngoài chèn nội dung tùy ý.
        String id = given != null && given.matches("[A-Za-z0-9-]{8,64}") ? given : UUID.randomUUID().toString();
        long start = System.nanoTime();

        exchange.getAttributes().put(ATTRIBUTE, id);
        // Ghi lúc sắp trả lời: service bên trong cũng trả header này, đặt sớm thì client nhận hai giá trị.
        exchange.getResponse().beforeCommit(() -> {
            exchange.getResponse().getHeaders().set(HEADER, id);
            return Mono.empty();
        });
        var forwarded = exchange.mutate().request(r -> r.headers(h -> h.set(HEADER, id))).build();
        return chain.filter(forwarded).doFinally(signal -> logAccess(forwarded, id, start));
    }

    /** WebFlux đổi luồng liên tục nên MDC chỉ đặt đúng quanh dòng log, không đặt cho cả request. */
    private static void logAccess(ServerWebExchange exchange, String id, long start) {
        // Docker và Prometheus hỏi /actuator liên tục, ghi lại thì log của người dùng chìm mất.
        if (exchange.getRequest().getPath().value().startsWith("/actuator")) return;
        MDC.put(ATTRIBUTE, id);
        try {
            var status = exchange.getResponse().getStatusCode();
            // Chỉ đường dẫn, không query string: có thể chứa từ khóa tìm tên hoặc số điện thoại bệnh nhân.
            log.info("{} {} status={} durationMs={}", exchange.getRequest().getMethod(), exchange.getRequest().getPath().value(),
                    status == null ? 0 : status.value(), (System.nanoTime() - start) / 1_000_000);
        } finally {
            MDC.remove(ATTRIBUTE);
        }
    }
}
