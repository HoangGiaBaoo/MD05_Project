package com.hospital.identity.service;

import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import com.hospital.common.security.JwtIssuer;
import com.hospital.identity.dto.LoginRequest;
import com.hospital.identity.dto.LoginResponse;
import com.hospital.identity.dto.UserResponse;
import com.hospital.identity.entity.UserStatus;
import com.hospital.identity.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;

@Slf4j
@Service
public class AuthService {
    /** Một câu cho mọi trường hợp: email lạ, sai mật khẩu, đang khóa tạm. Tách ra là chỉ cho kẻ dò biết email nào có thật. */
    static final String LOGIN_FAILED = "Email hoặc mật khẩu không đúng. Sai nhiều lần liên tiếp thì tài khoản bị khóa tạm 15 phút.";

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final JwtIssuer issuer;
    private final Clock clock;
    private final Duration tokenTtl;
    private final int maxFailedLogins;
    private final Duration lockDuration;
    private final String dummyHash;

    AuthService(UserRepository users, PasswordEncoder passwords, JwtIssuer issuer, Clock clock,
                @Value("${app.security.token-ttl}") Duration tokenTtl,
                @Value("${app.security.max-failed-logins}") int maxFailedLogins,
                @Value("${app.security.lock-duration}") Duration lockDuration) {
        this.users = users;
        this.passwords = passwords;
        this.issuer = issuer;
        this.clock = clock;
        this.tokenTtl = tokenTtl;
        this.maxFailedLogins = maxFailedLogins;
        this.lockDuration = lockDuration;
        this.dummyHash = passwords.encode("khong-ai-dung-mat-khau-nay");
    }

    // noRollbackFor: ném lỗi "sai mật khẩu" mà rollback thì số lần sai cũng mất theo, không bao giờ khóa được ai.
    @Transactional(noRollbackFor = BusinessException.class)
    public LoginResponse login(LoginRequest request) {
        var now = clock.instant();
        var user = users.findByEmailForUpdate(UserService.normalize(request.email())).orElse(null);
        // Email không tồn tại vẫn so một lần BCrypt, để thời gian trả lời không tố cáo điều đó.
        boolean matches = passwords.matches(request.password(), user == null ? dummyHash : user.getPasswordHash());

        if (user == null || user.isTemporarilyLocked(now)) throw failed();
        if (!matches) {
            user.loginFailed(maxFailedLogins, lockDuration, now);
            log.warn("Login failed userId={} temporarilyLocked={}", user.getId(), user.isTemporarilyLocked(now));
            throw failed();
        }
        // Đã đúng mật khẩu, tức là chủ tài khoản: nói rõ lý do được.
        if (user.getStatus() == UserStatus.LOCKED) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Tài khoản đã bị khóa, vui lòng liên hệ quản trị viên");
        }
        user.loginSucceeded();
        var token = issuer.issue(user.getId().toString(), user.getRole().name(), tokenTtl);
        log.info("Login succeeded userId={}", user.getId());
        return new LoginResponse(token.value(), token.expiresAt(), UserResponse.of(user));
    }

    private static BusinessException failed() {
        return new BusinessException(ErrorCode.UNAUTHORIZED, LOGIN_FAILED);
    }
}
