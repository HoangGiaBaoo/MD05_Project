package com.hospital.appointment.dto;

import java.time.Instant;

public record SlotResponse(Instant startAt, Instant endAt) {}
