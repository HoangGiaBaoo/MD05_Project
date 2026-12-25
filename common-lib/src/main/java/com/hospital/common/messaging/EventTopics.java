package com.hospital.common.messaging;

/**
 * Tên topic suy ra từ tên event: appointment.booked → appointment.events. Các event của cùng một đối tượng nằm chung topic
 * và chung khóa (id đối tượng) nên tới nơi đúng thứ tự: "đã đặt" luôn trước "đã hủy".
 */
public final class EventTopics {
    public static final String USER = "user.events";
    public static final String DOCTOR = "doctor.events";
    public static final String APPOINTMENT = "appointment.events";
    public static final String EXAMINATION = "examination.events";
    public static final String INVOICE = "invoice.events";

    public static final String TYPE_HEADER = "eventType";
    public static final String ID_HEADER = "eventId";

    private EventTopics() {}

    static String of(String eventType) {
        return eventType.substring(0, eventType.indexOf('.')) + ".events";
    }
}
