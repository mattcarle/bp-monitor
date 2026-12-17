package com.carle7.bpmonitor.reading;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import com.carle7.bpmonitor.schedule.Schedule;

import java.time.Instant;
import java.time.LocalDate;

/** One blood pressure reading: the cell for a day and a reading time (slot) of a schedule. */
@Entity
@Table(name = "reading", uniqueConstraints = @UniqueConstraint(columnNames = {"schedule_id", "reading_date", "slot_index"}))
public class Reading {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "schedule_id", nullable = false)
    private Schedule schedule;

    @Column(name = "reading_date", nullable = false)
    private LocalDate readingDate;

    /** 0-based index into the schedule's reading times. */
    @Column(name = "slot_index", nullable = false)
    private int slotIndex;

    @Column(nullable = false)
    private int systolic;

    @Column(nullable = false)
    private int diastolic;

    /** When the reading was entered (or last changed). */
    @Column(name = "entered_at", nullable = false)
    private Instant enteredAt;

    protected Reading() {
        // for JPA
    }

    public Reading(Schedule schedule, LocalDate readingDate, int slotIndex) {
        this.schedule = schedule;
        this.readingDate = readingDate;
        this.slotIndex = slotIndex;
    }

    public Long getId() { return id; }
    public LocalDate getReadingDate() { return readingDate; }
    public int getSlotIndex() { return slotIndex; }
    public int getSystolic() { return systolic; }
    public int getDiastolic() { return diastolic; }
    public Instant getEnteredAt() { return enteredAt; }

    public void set(int systolic, int diastolic, Instant enteredAt) {
        this.systolic = systolic;
        this.diastolic = diastolic;
        this.enteredAt = enteredAt;
    }
}
