package com.hospital.identity.dto;

import java.time.Instant;

public record LoginResponse(String accessToken, Instant expiresAt, UserResponse user) {}
