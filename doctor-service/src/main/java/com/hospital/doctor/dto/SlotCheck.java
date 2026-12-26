package com.hospital.doctor.dto;

import java.time.Instant;

/** Trả lời appointment-service: giờ này có đặt được không (BR-03). Khung đã có người đặt hay chưa thì service này không biết. */
public record SlotCheck(boolean bookable, Instant startAt, Instant endAt, String doctorName) {}
