package com.hospital.appointment.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/**
 * Số liệu nghiệp vụ trên Grafana. Đăng ký ngay lúc khởi động để Prometheus thấy số 0: bộ đếm chỉ hiện ra khi đã bằng 1 thì
 * increase() không coi đó là tăng, lượt đặt đầu tiên sau mỗi lần triển khai sẽ biến mất.
 */
@Component
class BookingMetrics {
    final Counter booked;
    final Counter slotConflicts;      // số lần database chặn được đặt trùng (BR-01)

    BookingMetrics(MeterRegistry registry) {
        booked = registry.counter("appointments.booked");
        slotConflicts = registry.counter("appointments.slot.conflict");
    }
}
