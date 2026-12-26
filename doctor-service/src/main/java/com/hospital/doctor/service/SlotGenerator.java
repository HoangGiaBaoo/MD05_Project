package com.hospital.doctor.service;

import com.hospital.doctor.dto.Slot;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Chia ca làm việc thành các khung giờ khám. Khung giờ không lưu ở đâu cả, lúc nào cần thì tính lại từ ca. */
public final class SlotGenerator {
    private SlotGenerator() {}

    /** Đoạn cuối ca không đủ một lượt thì bỏ: 8:00–9:50 mỗi lượt 30 phút được 3 lượt, 9:30 không nhận khách. */
    public static List<Slot> slots(Instant startAt, Instant endAt, int slotMinutes) {
        var length = Duration.ofMinutes(slotMinutes);
        var slots = new ArrayList<Slot>();
        for (var from = startAt; !from.plus(length).isAfter(endAt); from = from.plus(length)) {
            slots.add(new Slot(from, from.plus(length)));
        }
        return slots;
    }
}
