package com.hospital.billing;

import com.hospital.billing.entity.Invoice;
import com.hospital.billing.entity.InvoiceStatus;
import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InvoiceStatusTest {
    /** Đúng bằng bảng trong docs/01-nghiep-vu.md §4; mọi cặp không liệt kê đều phải bị từ chối. */
    @Test
    void chiChoPhepDungCacCapTrongBang() {
        var allowed = Set.of("UNPAID>PAID", "UNPAID>VOID");
        for (var from : InvoiceStatus.values()) {
            for (var to : InvoiceStatus.values()) {
                assertThat(from.canMoveTo(to)).as(from + ">" + to).isEqualTo(allowed.contains(from + ">" + to));
            }
        }
    }

    @Test
    void daTraHoacDaHuyLaHet() {
        var paid = invoice();
        paid.pay();
        assertInvalid(paid::pay);
        assertInvalid(() -> paid.voidWith("nhầm"));
        assertThat(paid.getVoidReason()).isNull();

        var voided = invoice();
        voided.voidWith("lập nhầm");
        assertInvalid(voided::pay);
        assertThat(voided.getStatus()).isEqualTo(InvoiceStatus.VOID);
    }

    private static Invoice invoice() {
        return new Invoice(UUID.randomUUID(), UUID.randomUUID(), "Bệnh nhân", Instant.EPOCH, List.of(), Instant.EPOCH);
    }

    private static void assertInvalid(ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getCode()).isEqualTo(ErrorCode.INVALID_STATE));
    }
}
