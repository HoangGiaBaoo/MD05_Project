package com.hospital.identity.service;

import com.hospital.common.api.PageResponse;
import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import com.hospital.common.messaging.OutboxService;
import com.hospital.common.security.CurrentUser;
import com.hospital.identity.dto.CreateUserRequest;
import com.hospital.identity.dto.RegisterRequest;
import com.hospital.identity.dto.UserResponse;
import com.hospital.identity.entity.Role;
import com.hospital.identity.entity.User;
import com.hospital.identity.entity.UserStatus;
import com.hospital.identity.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final OutboxService outbox;
    private final Clock clock;

    @Transactional
    public UserResponse registerPatient(RegisterRequest r) {
        return UserResponse.of(create(UUID.randomUUID(), r.email(), r.password(), r.fullName(), Role.PATIENT));
    }

    @Transactional
    public UserResponse createStaff(CreateUserRequest r) {
        if (r.role() == Role.PATIENT) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Bệnh nhân tự đăng ký, hoặc lễ tân tạo hồ sơ tại quầy");
        }
        return UserResponse.of(create(UUID.randomUUID(), r.email(), r.password(), r.fullName(), r.role()));
    }

    /** Ghi tài khoản và event trong cùng transaction. Không kiểm "email đã có chưa" trước: để ràng buộc unique quyết định. */
    @Transactional
    public User create(UUID id, String email, String rawPassword, String fullName, Role role) {
        var user = new User(id, normalize(email), passwords.encode(rawPassword), fullName.strip(), role, clock.instant());
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "Email này đã được dùng, hãy đăng nhập hoặc chọn email khác");
        }
        if (role == Role.PATIENT) {
            outbox.append(PatientRegistered.TYPE, id, new PatientRegistered(id));
        }
        log.info("User created userId={} role={}", id, role);
        return user;
    }

    @Transactional(readOnly = true)
    public UserResponse get(UUID id) {
        return UserResponse.of(find(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> search(Role role, Pageable pageable) {
        return PageResponse.of(users.search(role, pageable), UserResponse::of);
    }

    @Transactional
    public UserResponse changeStatus(CurrentUser admin, UUID id, UserStatus status) {
        if (admin.id().equals(id)) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "Không thể tự khóa tài khoản đang đăng nhập");
        }
        User user = find(id);
        if (status == UserStatus.LOCKED) user.lock();
        else user.unlock();
        log.info("User status changed userId={} status={} by={}", id, status, admin.id());
        return UserResponse.of(user);
    }

    private User find(UUID id) {
        return users.findById(id).orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy tài khoản"));
    }

    static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
