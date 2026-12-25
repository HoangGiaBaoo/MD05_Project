package com.hospital.common.security;

import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

/** Danh tính người gọi, luôn lấy từ token — không bao giờ lấy từ body hay query. */
public record CurrentUser(UUID id, String role) {
    public static CurrentUser of(Jwt jwt) {
        return new CurrentUser(UUID.fromString(jwt.getSubject()), jwt.getClaimAsString("role"));
    }

    public boolean is(String expectedRole) {
        return expectedRole.equals(role);
    }
}
