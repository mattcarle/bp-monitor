package com.carle7.bpmonitor.reminder;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;

public interface ReminderLogRepository extends JpaRepository<ReminderLog, Long> {

    boolean existsByScheduleIdAndReadingDateAndSlotIndex(Long scheduleId, LocalDate date, int slot);

    @Modifying
    @Query("delete from ReminderLog l where l.scheduleId = :scheduleId")
    void deleteBySchedule(@Param("scheduleId") Long scheduleId);
}
