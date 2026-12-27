package com.hospital.billing.service;

import com.hospital.billing.entity.Invoice;
import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import com.hospital.common.security.CurrentUser;

import java.util.Optional;

/** Lớp phân quyền thứ hai: hóa đơn này có phải của người gọi không. Vai trò nào gọi được API nào đã kiểm ở controller. */
public final class InvoiceAccess {
    private InvoiceAccess() {}

    /** Của người khác thì trả lời y như không tồn tại: báo 403 là đã xác nhận có hóa đơn đó. */
    public static Invoice require(Optional<Invoice> found, CurrentUser caller) {
        return found.filter(i -> switch (caller.role()) {
            case "RECEPTIONIST", "ADMIN" -> true;
            case "PATIENT" -> i.getPatientId().equals(caller.id());
            default -> false;
        }).orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy hóa đơn"));
    }
}
