package com.hospital.doctor.controller;

import com.hospital.doctor.dto.Slot;
import com.hospital.doctor.dto.SlotCheck;
import com.hospital.doctor.service.ShiftService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Chỉ cho service khác gọi: gateway không có route /internal, và token phải mang vai trò SERVICE. */
@RestController
@RequestMapping("/internal/doctors/{id}")
@RequiredArgsConstructor
class InternalDoctorController {
    private final ShiftService shifts;

    @GetMapping("/slots")
    @PreAuthorize("hasRole('SERVICE')")
    List<Slot> slots(@PathVariable UUID id, @RequestParam LocalDate date) {
        return shifts.slots(id, date);
    }

    @GetMapping("/slot")
    @PreAuthorize("hasRole('SERVICE')")
    SlotCheck check(@PathVariable UUID id, @RequestParam Instant startAt) {
        return shifts.check(id, startAt);
    }
}
