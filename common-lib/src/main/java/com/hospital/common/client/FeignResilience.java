package com.hospital.common.client;

import feign.FeignException;
import feign.Request.HttpMethod;
import feign.RetryableException;
import feign.Retryer;
import feign.codec.ErrorDecoder;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JConfigBuilder;
import org.springframework.cloud.client.circuitbreaker.Customizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Cách mọi Feign client đối phó với service kia chậm hoặc chết: thử lại vài lần, hỏng liên tiếp thì ngắt mạch để trả lời
 * ngay thay vì bắt từng người dùng chờ hết timeout. Hết cách thì GlobalExceptionHandler trả 503.
 */
@Configuration
public class FeignResilience {
    @Bean
    Retryer retryer() {
        return new GetOnlyRetryer();
    }

    /** Mặc định Feign chỉ thử lại khi đứt kết nối; service đang khởi động lại thì trả 5xx, cũng đáng thử lại. */
    @Bean
    ErrorDecoder errorDecoder() {
        return (method, response) -> {
            var error = FeignException.errorStatus(method, response);
            return response.status() < 500 ? error : new RetryableException(response.status(), error.getMessage(),
                    response.request().httpMethod(), error, (Long) null, response.request());
        };
    }

    @Bean
    Customizer<Resilience4JCircuitBreakerFactory> circuitBreaker() {
        var config = CircuitBreakerConfig.custom()
                .slidingWindowSize(10).minimumNumberOfCalls(5).failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(10)).permittedNumberOfCallsInHalfOpenState(2)
                .ignoreExceptions(FeignException.FeignClientException.class)   // 4xx: service kia vẫn khỏe, lỗi ở người gọi
                .build();
        return factory -> factory.configureDefault(id -> new Resilience4JConfigBuilder(id).circuitBreakerConfig(config).build());
    }

    /** Chỉ thử lại GET: gửi lại một lệnh ghi có thể ghi hai lần. Tối đa 3 lần gọi, mỗi lần chờ 2 giây, vẫn dưới 10 giây của gateway. */
    static class GetOnlyRetryer extends Retryer.Default {
        GetOnlyRetryer() {
            super(100, 500, 3);
        }

        @Override
        public void continueOrPropagate(RetryableException e) {
            if (e.method() != HttpMethod.GET) throw e;
            super.continueOrPropagate(e);
        }

        @Override
        public Retryer clone() {
            return new GetOnlyRetryer();
        }
    }
}
