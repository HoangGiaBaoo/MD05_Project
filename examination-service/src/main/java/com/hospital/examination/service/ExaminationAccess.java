package com.hospital.examination.service;

import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import com.hospital.common.security.CurrentUser;
import com.hospital.examination.entity.Examination;

import java.util.Optional;

/** BR-12: chỉ bệnh nhân đó và bác sĩ đã khám. Quản trị và lễ tân cũng không được, dù có lọt qua lớp kiểm vai trò. */
public final class ExaminationAccess {
    private ExaminationAccess() {}

    /** Của người khác thì trả lời y như không tồn tại: báo 403 là đã xác nhận người đó có đi khám. */
    public static Examination require(Optional<Examination> found, CurrentUser caller) {
        return found.filter(e -> switch (caller.role()) {
            case "PATIENT" -> e.getPatientId().equals(caller.id());
            case "DOCTOR" -> e.getDoctorId().equals(caller.id());
            default -> false;
        }).orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy kết quả khám"));
    }
}
