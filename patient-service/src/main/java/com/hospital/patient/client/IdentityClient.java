package com.hospital.patient.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.Optional;
import java.util.UUID;

/** dismiss404: không tìm thấy là một câu trả lời (rỗng), không phải sự cố. */
@FeignClient(name = "identity-service", url = "${app.clients.identity-service}", dismiss404 = true)
public interface IdentityClient {
    record Account(UUID id, String fullName) {}

    @GetMapping("/internal/users/{id}")
    Optional<Account> findUser(@PathVariable UUID id);
}
