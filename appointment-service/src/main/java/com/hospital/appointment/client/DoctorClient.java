package com.hospital.appointment.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Rỗng = không có bác sĩ này. Service kia chết thì ném lỗi và người dùng nhận 503, không đặt "tạm". */
@FeignClient(name = "doctor-service", url = "${app.clients.doctor-service}", dismiss404 = true)
public interface DoctorClient {
    record Slot(Instant startAt, Instant endAt) {}

    record SlotCheck(boolean bookable, Instant startAt, Instant endAt, String doctorName) {}

    // Không ghi rõ ISO thì Feign in ngày theo ngôn ngữ của máy ("1/11/27") và bên kia không đọc được.
    @GetMapping("/internal/doctors/{doctorId}/slots")
    Optional<List<Slot>> slots(@PathVariable UUID doctorId, @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date);

    @GetMapping("/internal/doctors/{doctorId}/slot")
    Optional<SlotCheck> checkSlot(@PathVariable UUID doctorId, @RequestParam Instant startAt);
}
