package com.hospital.patient.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "patients")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Patient {
    @Id
    private UUID id;
    private String fullName;
    private LocalDate dateOfBirth;
    @Enumerated(EnumType.STRING)
    private Gender gender;
    private String phone;
    private String address;
    private Instant createdAt;
    @Version
    private Long version;           // kiểu Long, để null: JPA biết đây là bản ghi mới dù id đã có sẵn

    public Patient(UUID id, String fullName, Instant now) {
        this.id = id;
        this.fullName = fullName;
        this.createdAt = now;
    }

    public void update(String fullName, LocalDate dateOfBirth, Gender gender, String phone, String address) {
        this.fullName = fullName;
        this.dateOfBirth = dateOfBirth;
        this.gender = gender;
        this.phone = phone;
        this.address = address;
    }
}
