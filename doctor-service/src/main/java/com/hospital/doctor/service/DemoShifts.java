package com.hospital.doctor.service;

import com.hospital.doctor.entity.WorkShift;
import com.hospital.doctor.repository.DoctorRepository;
import com.hospital.doctor.repository.WorkShiftRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

/**
 * Xếp sẵn ca cho hai bác sĩ demo, để lúc nào mở trang web cũng có giờ mà đặt. Không để trong migration được vì ngày trong đó
 * đứng yên. Ngày nào đã có ca (kể cả ca đã hủy) thì không đụng tới.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class DemoShifts {
    private static final List<UUID> DOCTORS = List.of(UUID.fromString("00000000-0000-4000-8000-000000000021"),
            UUID.fromString("00000000-0000-4000-8000-000000000022"));

    private final DoctorRepository doctors;
    private final WorkShiftRepository shifts;
    private final Clock clock;
    @Value("${app.zone}")
    private ZoneId zone;
    @Value("${app.demo.shift-days}")
    private int days;

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "0 5 0 * * *", zone = "${app.zone}")
    @Transactional
    public void fill() {
        var today = LocalDate.now(clock.withZone(zone));
        int added = 0;
        for (UUID doctorId : DOCTORS) {
            if (!doctors.existsById(doctorId)) continue;
            for (var date = today.plusDays(1); !date.isAfter(today.plusDays(days)); date = date.plusDays(1)) {
                if (date.getDayOfWeek() == DayOfWeek.SUNDAY || shifts.existsByDoctorIdAndWorkDate(doctorId, date)) continue;
                shifts.save(WorkShift.open(doctorId, date, LocalTime.of(8, 0), LocalTime.of(11, 30), 30, zone));
                shifts.save(WorkShift.open(doctorId, date, LocalTime.of(13, 30), LocalTime.of(17, 0), 30, zone));
                added += 2;
            }
        }
        if (added > 0) log.info("Demo shifts added count={}", added);
    }
}
