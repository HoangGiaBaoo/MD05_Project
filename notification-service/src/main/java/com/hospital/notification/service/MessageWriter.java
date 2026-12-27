package com.hospital.notification.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Event nào thì báo cho ai, viết gì: đúng bằng bảng trong docs/01-nghiep-vu.md §8. */
@Component
public class MessageWriter {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm 'ngày' dd/MM/yyyy");

    public record Message(UUID recipientId, String text) {}

    /** Gộp trường của mọi event cần báo; event nào không có trường nào thì trường đó null. */
    record Payload(UUID patientId, UUID doctorId, Instant startAt, Instant oldStartAt, BigDecimal totalAmount) {}

    private final JsonMapper json;
    private final ZoneId zone;

    public MessageWriter(JsonMapper json, @Value("${app.zone}") ZoneId zone) {
        this.json = json;
        this.zone = zone;
    }

    /** Rỗng = event không cần báo cho ai. */
    public List<Message> write(String eventType, String body) {
        return switch (eventType) {
            case "appointment.booked" -> {
                var e = read(body);
                yield both(e, "Đã nhận yêu cầu đặt lịch khám lúc " + at(e.startAt()) + ", vui lòng chờ xác nhận",
                        "Có yêu cầu đặt lịch khám mới lúc " + at(e.startAt()));
            }
            case "appointment.confirmed" -> {
                var e = read(body);
                yield patient(e, "Lịch khám lúc " + at(e.startAt()) + " đã được xác nhận");
            }
            case "appointment.rescheduled" -> {
                var e = read(body);
                String text = "Lịch khám đổi từ " + at(e.oldStartAt()) + " sang " + at(e.startAt());
                yield both(e, text + ", vui lòng chờ xác nhận lại", text);
            }
            case "appointment.cancelled" -> {
                var e = read(body);
                String text = "Lịch khám lúc " + at(e.startAt()) + " đã hủy";
                yield both(e, text, text);
            }
            case "examination.completed" -> patient(read(body), "Đã có kết quả khám, đăng nhập để xem");
            case "invoice.created" -> {
                var e = read(body);
                yield patient(e, "Có hóa đơn mới: " + money(e.totalAmount()));
            }
            case "invoice.paid" -> {
                var e = read(body);
                yield patient(e, "Hóa đơn " + money(e.totalAmount()) + " đã được thanh toán");
            }
            default -> List.of();
        };
    }

    private Payload read(String body) {
        return json.readValue(body, Payload.class);
    }

    private static List<Message> patient(Payload e, String text) {
        return List.of(new Message(e.patientId(), text));
    }

    private static List<Message> both(Payload e, String toPatient, String toDoctor) {
        return List.of(new Message(e.patientId(), toPatient), new Message(e.doctorId(), toDoctor));
    }

    private String at(Instant time) {
        return TIME.format(time.atZone(zone));
    }

    private static String money(BigDecimal amount) {
        return NumberFormat.getIntegerInstance(Locale.of("vi", "VN")).format(amount) + " đồng";
    }
}
