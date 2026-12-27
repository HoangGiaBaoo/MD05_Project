package com.hospital.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Nối mã truy vết của gateway vào mọi dòng log của request, và ghi một dòng cho mỗi request: service chỉ đọc dữ liệu thì không có dòng
 * log nghiệp vụ nào, thiếu dòng này là chuỗi truy vết trên Kibana bị đứt ở đó.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)   // trước Spring Security, để log 401/403 cũng có mã
public class CorrelationIdFilter extends OncePerRequestFilter {
    public static final String HEADER = "X-Correlation-Id";
    public static final String MDC_KEY = "correlationId";
    private static final Logger log = LoggerFactory.getLogger("access");

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String id = req.getHeader(HEADER);
        if (id == null || !id.matches("[A-Za-z0-9-]{8,64}")) id = UUID.randomUUID().toString();
        long start = System.nanoTime();
        MDC.put(MDC_KEY, id);
        res.setHeader(HEADER, id);
        try {
            chain.doFilter(req, res);
        } finally {
            // Chỉ đường dẫn, không query string: có thể chứa họ tên, số điện thoại, email. Bỏ /actuator: Docker và Prometheus hỏi liên tục.
            if (!req.getRequestURI().startsWith("/actuator")) {
                log.info("{} {} status={} durationMs={}", req.getMethod(), req.getRequestURI(), res.getStatus(),
                        (System.nanoTime() - start) / 1_000_000);
            }
            MDC.remove(MDC_KEY);
        }
    }
}
