package com.hospital.notification;

import com.hospital.notification.service.MessageWriter;
import com.hospital.notification.service.MessageWriter.Message;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

import java.time.ZoneId;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class MessageWriterTest {
    static final UUID PATIENT = UUID.randomUUID();
    static final UUID DOCTOR = UUID.randomUUID();
    final MessageWriter writer = new MessageWriter(JsonMapper.builder().build(), ZoneId.of("Asia/Ho_Chi_Minh"));

    /** Cùng một thời điểm nhưng ở Việt Nam đã sang ngày hôm sau: 18:30Z ngày 10 là 01:30 ngày 11. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "appointment.booked      | Đã nhận yêu cầu đặt lịch khám lúc 01:30 ngày 11/01/2027, vui lòng chờ xác nhận "
                    + "| Có yêu cầu đặt lịch khám mới lúc 01:30 ngày 11/01/2027",
            "appointment.confirmed   | Lịch khám lúc 01:30 ngày 11/01/2027 đã được xác nhận |",
            "appointment.rescheduled | Lịch khám đổi từ 09:00 ngày 09/01/2027 sang 01:30 ngày 11/01/2027, vui lòng chờ xác nhận lại "
                    + "| Lịch khám đổi từ 09:00 ngày 09/01/2027 sang 01:30 ngày 11/01/2027",
            "appointment.cancelled   | Lịch khám lúc 01:30 ngày 11/01/2027 đã hủy | Lịch khám lúc 01:30 ngày 11/01/2027 đã hủy",
            "examination.completed   | Đã có kết quả khám, đăng nhập để xem |",
            "invoice.created         | Có hóa đơn mới: 310.000 đồng |",
            "invoice.paid            | Hóa đơn 310.000 đồng đã được thanh toán |"})
    void dungNguoiDungNoiDung(String type, String toPatient, String toDoctor) {
        var messages = writer.write(type, """
                {"patientId":"%s","doctorId":"%s","startAt":"2027-01-10T18:30:00Z","oldStartAt":"2027-01-09T02:00:00Z","totalAmount":310000.00,
                 "items":[{"code":"BLOOD_TEST","quantity":2}]}""".formatted(PATIENT, DOCTOR));
        assertThat(messages).filteredOn(m -> m.recipientId().equals(PATIENT)).extracting(Message::text).containsExactly(toPatient);
        assertThat(messages).filteredOn(m -> m.recipientId().equals(DOCTOR)).extracting(Message::text)
                .isEqualTo(toDoctor == null ? java.util.List.of() : java.util.List.of(toDoctor));
    }

    @Test
    void eventLaThiKhongBaoAi() {
        assertThat(writer.write("appointment.archived", "{}")).isEmpty();
    }
}
