package com.hospital.identity.controller;

import com.hospital.identity.dto.UserSummary;
import com.hospital.identity.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Chỉ cho service khác gọi: gateway không có route /internal, và token phải mang vai trò SERVICE. */
@RestController
@RequestMapping("/internal/users")
@RequiredArgsConstructor
class InternalUserController {
    private final UserService users;

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('SERVICE')")
    UserSummary summary(@PathVariable UUID id) {
        var user = users.get(id);
        return new UserSummary(user.id(), user.fullName());
    }
}
