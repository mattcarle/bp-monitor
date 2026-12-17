package com.carle7.bpmonitor.reading;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ReadingRepository extends JpaRepository<Reading, Long> {

    List<Reading> findByScheduleId(Long scheduleId);

    Optional<Reading> findByScheduleIdAndReadingDateAndSlotIndex(Long scheduleId, LocalDate date, int slot);

    boolean existsByScheduleIdAndReadingDateAndSlotIndex(Long scheduleId, LocalDate date, int slot);

    long countByScheduleId(Long scheduleId);

    @Query("select count(r) from Reading r where r.schedule.id = :scheduleId "
            + "and (r.readingDate < :start or r.readingDate > :end)")
    long countOutside(@Param("scheduleId") Long scheduleId, @Param("start") LocalDate start, @Param("end") LocalDate end);

    @Modifying
    @Query("delete from Reading r where r.schedule.id = :scheduleId")
    void deleteBySchedule(@Param("scheduleId") Long scheduleId);
}
