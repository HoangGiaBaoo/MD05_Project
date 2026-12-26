package com.hospital.appointment.entity;

import java.util.List;
import java.util.Map;
import java.util.Set;

public enum AppointmentStatus {
    PENDING, CONFIRMED, COMPLETED, CANCELLED, NO_SHOW;

    /** Đang giữ khung giờ. Phải khớp với mệnh đề where của hai index ux_appointments_*. */
    public static final List<AppointmentStatus> HOLDING_SLOT = List.of(PENDING, CONFIRMED, COMPLETED);

    private static final Map<AppointmentStatus, Set<AppointmentStatus>> NEXT = Map.of(
            PENDING, Set.of(CONFIRMED, CANCELLED),
            CONFIRMED, Set.of(PENDING, COMPLETED, CANCELLED, NO_SHOW),   // PENDING: đổi giờ thì phải xác nhận lại
            COMPLETED, Set.of(), CANCELLED, Set.of(), NO_SHOW, Set.of());

    public boolean canMoveTo(AppointmentStatus to) {
        return NEXT.get(this).contains(to);
    }
}
