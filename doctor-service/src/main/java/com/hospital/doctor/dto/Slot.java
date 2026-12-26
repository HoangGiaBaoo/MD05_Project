package com.hospital.doctor.dto;

import java.time.Instant;

public record Slot(Instant startAt, Instant endAt) {}
