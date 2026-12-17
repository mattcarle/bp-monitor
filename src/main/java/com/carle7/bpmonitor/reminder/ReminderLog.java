package com.carle7.bpmonitor.reminder;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.time.LocalDate;

/** Records that the reminder for a reading was sent, so it is sent only once. */
@Entity
@Table(name = "reminder_log", uniqueConstraints = @UniqueConstraint(columnNames = {"schedule_id", "reading_date", "slot_index"}))
public class ReminderLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "schedule_id", nullable = false)
    private Long scheduleId;

    @Column(name = "reading_date", nullable = false)
    private LocalDate readingDate;

    @Column(name = "slot_index", nullable = false)
    private int slotIndex;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt;

    protected ReminderLog() {
        // for JPA
    }

    public ReminderLog(Long scheduleId, LocalDate readingDate, int slotIndex, Instant sentAt) {
        this.scheduleId = scheduleId;
        this.readingDate = readingDate;
        this.slotIndex = slotIndex;
        this.sentAt = sentAt;
    }
}
