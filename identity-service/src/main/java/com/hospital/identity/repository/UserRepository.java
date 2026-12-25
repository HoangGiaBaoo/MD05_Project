package com.hospital.identity.repository;

import com.hospital.identity.entity.Role;
import com.hospital.identity.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    /** Khóa dòng: nhiều lần thử mật khẩu gửi cùng lúc phải xếp hàng, nếu không thì cùng lọt qua giới hạn 5 lần. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.email = :email")
    Optional<User> findByEmailForUpdate(String email);

    @Query("select u from User u where :role is null or u.role = :role")
    Page<User> search(Role role, Pageable pageable);
}
