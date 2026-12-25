package com.hospital.common.client;

import com.hospital.common.security.JwtIssuer;
import com.hospital.common.web.CorrelationIdFilter;
import feign.RequestInterceptor;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class FeignHeaders {
    /** Mọi lời gọi /internal/** mang token SERVICE sống 1 phút; không chuyển tiếp token của người dùng. */
    @Bean
    RequestInterceptor internalCallHeaders(JwtIssuer issuer, @Value("${spring.application.name}") String self) {
        return template -> {
            String id = MDC.get(CorrelationIdFilter.MDC_KEY);
            if (id != null) template.header(CorrelationIdFilter.HEADER, id);
            template.header("Authorization", "Bearer " + issuer.issue(self, "SERVICE", Duration.ofMinutes(1)).value());
        };
    }
}
