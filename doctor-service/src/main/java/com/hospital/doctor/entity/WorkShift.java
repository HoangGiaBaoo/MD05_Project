package com.hospital.doctor.entity;

import com.hospital.common.error.BusinessException;
import com.hospital.common.error.ErrorCode;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.UUID;

/** Bác sĩ X, ngày D, từ giờ A đến giờ B, mỗi lượt N phút. */
@Entity
@Table(name = "work_shifts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WorkShift {
    @Id
    private UUID id;
    private UUID doctorId;
    private LocalDate workDate;
    private Instant startAt;
    private Instant endAt;
    private int slotMinutes;
    @Enumerated(EnumType.STRING)
    private ShiftStatus status;
    @Version
    private Long version;

    public static WorkShift open(UUID doctorId, LocalDate date, LocalTime from, LocalTime to, int slotMinutes, ZoneId zone) {
        var shift = new WorkShift();
        shift.id = UUID.randomUUID();
        shift.doctorId = doctorId;
        shift.workDate = date;
        shift.startAt = date.atTime(from).atZone(zone).toInstant();   // giờ trên đồng hồ ở Việt Nam, không phải giờ của máy chủ
        shift.endAt = date.atTime(to).atZone(zone).toInstant();
        shift.slotMinutes = slotMinutes;
        shift.status = ShiftStatus.OPEN;
        return shift;
    }

    public void cancel(Instant now) {
        if (status == ShiftStatus.CANCELLED) throw new BusinessException(ErrorCode.INVALID_STATE, "Ca làm việc này đã hủy rồi");
        // Ca đang diễn ra có thể đã khám xong một số người; hủy cả ca sẽ hủy nhầm lịch của họ.
        if (!now.isBefore(startAt)) throw new BusinessException(ErrorCode.INVALID_STATE, "Ca đã bắt đầu nên không hủy được nữa");
        status = ShiftStatus.CANCELLED;
    }
}
