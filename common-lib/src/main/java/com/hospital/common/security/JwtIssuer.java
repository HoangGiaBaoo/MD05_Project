package com.hospital.common.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/** identity-service ký token người dùng; các service khác chỉ ký token vai trò SERVICE cho chính mình (FeignHeaders). */
@Component
public class JwtIssuer {
    private final JwtEncoder encoder;
    private final Clock clock;

    public JwtIssuer(@Value("${app.security.jwt-secret}") String secret, Clock clock) {
        byte[] key = secret.getBytes(StandardCharsets.UTF_8);
        // Kiểm ngay lúc khởi động: khóa yếu thì ai cũng dò ra được và tự ký token ADMIN.
        if (key.length < 32) throw new IllegalStateException("JWT_SECRET must be at least 32 bytes");
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        this.clock = clock;
    }

    public Token issue(String subject, String role, Duration ttl) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(ttl);
        var claims = JwtClaimsSet.builder().subject(subject).claim("role", role).issuedAt(now).expiresAt(expiresAt).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return new Token(encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue(), expiresAt);
    }

    public record Token(String value, Instant expiresAt) {}
}
