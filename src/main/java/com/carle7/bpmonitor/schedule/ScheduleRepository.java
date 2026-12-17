package com.carle7.bpmonitor.schedule;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ScheduleRepository extends JpaRepository<Schedule, Long> {

    List<Schedule> findByUserIdOrderByStartDateAscIdAsc(Long userId);

    Optional<Schedule> findByIdAndUserId(Long id, Long userId);

    Optional<Schedule> findByReminderToken(String reminderToken);

    /** The user's other schedules whose dates overlap [start, end]. */
    @Query("select s from Schedule s where s.user.id = :userId and s.id <> :excludeId "
            + "and s.startDate <= :end and s.endDate >= :start order by s.startDate")
    List<Schedule> findOverlapping(@Param("userId") Long userId, @Param("excludeId") Long excludeId,
                                   @Param("start") LocalDate start, @Param("end") LocalDate end);

    /** Schedules that could need a reminder in the window [from, to] (the dates are padded for time zones). */
    @Query("select s from Schedule s join fetch s.user u where s.remindersEnabled = true and s.completed = false "
            + "and u.active = true and s.startDate <= :to and s.endDate >= :from")
    List<Schedule> findReminderCandidates(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
