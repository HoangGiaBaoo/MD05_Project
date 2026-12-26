package com.hospital.appointment.service;

import com.hospital.appointment.entity.Appointment;
import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import com.hospital.common.security.CurrentUser;

import java.util.Optional;

/** Lớp phân quyền thứ hai: lịch này có phải của người gọi không. Vai trò nào gọi được API nào đã kiểm ở controller. */
public final class AppointmentAccess {
    private AppointmentAccess() {}

    /** Của người khác thì trả lời y như không tồn tại: báo 403 là đã xác nhận có lịch hẹn đó. */
    public static Appointment require(Optional<Appointment> found, CurrentUser caller) {
        return found.filter(a -> switch (caller.role()) {
            case "RECEPTIONIST" -> true;
            case "PATIENT" -> a.getPatientId().equals(caller.id());
            case "DOCTOR" -> a.getDoctorId().equals(caller.id());
            default -> false;
        }).orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy lịch hẹn"));
    }
}
