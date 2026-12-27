package com.hospital.billing;

import com.hospital.billing.entity.Invoice;
import com.hospital.billing.service.InvoiceAccess;
import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import com.hospital.common.security.CurrentUser;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OwnershipTest {
    final UUID patientId = UUID.randomUUID();
    final Invoice invoice = new Invoice(UUID.randomUUID(), patientId, "Bệnh nhân", Instant.EPOCH, List.of(), Instant.EPOCH);

    @Test
    void chuHoaDonLeTanVaQuanTriXemDuoc() {
        for (var caller : new CurrentUser[]{new CurrentUser(patientId, "PATIENT"),
                new CurrentUser(UUID.randomUUID(), "RECEPTIONIST"), new CurrentUser(UUID.randomUUID(), "ADMIN")}) {
            assertThat(InvoiceAccess.require(Optional.of(invoice), caller)).isSameAs(invoice);
        }
    }

    @Test
    void nguoiKhacNhanDungCauTraLoiNhuKhongTonTai() {
        var missing = messageOf(Optional.empty(), new CurrentUser(patientId, "PATIENT"));
        for (var caller : new CurrentUser[]{new CurrentUser(UUID.randomUUID(), "PATIENT"), new CurrentUser(patientId, "DOCTOR")}) {
            assertThat(messageOf(Optional.of(invoice), caller)).isEqualTo(missing);
        }
    }

    private static String messageOf(Optional<Invoice> found, CurrentUser caller) {
        var holder = new String[1];
        assertThatThrownBy(() -> InvoiceAccess.require(found, caller)).isInstanceOfSatisfying(BusinessException.class, e -> {
            assertThat(e.getCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
            holder[0] = e.getMessage();
        });
        return holder[0];
    }
}
