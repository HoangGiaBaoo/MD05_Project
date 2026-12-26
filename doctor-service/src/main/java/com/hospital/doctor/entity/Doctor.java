package com.hospital.doctor.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Entity
@Table(name = "doctors")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Doctor {
    @Id
    private UUID id;               // = users.id của tài khoản vai trò DOCTOR
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Specialty specialty;
    private String fullName;
    private String description;
    @Version
    private Long version;          // kiểu Long, để null: JPA biết đây là bản ghi mới dù id đã có sẵn

    public Doctor(UUID id) {
        this.id = id;
    }

    public void update(String fullName, Specialty specialty, String description) {
        this.fullName = fullName;
        this.specialty = specialty;
        this.description = description;
    }
}
