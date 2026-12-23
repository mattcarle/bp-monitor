package com.carle7.bpmonitor.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

@Entity
@Table(name = "app_user")
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The user's account id at the shared identity provider (the OIDC `sub` claim). Null only for a row not yet linked. */
    @Column(name = "external_id", unique = true, length = 64)
    private String externalId;

    /** The email address, lower-cased (kept in step with {@link #email}; unique). No longer a login name. */
    @Column(nullable = false, unique = true)
    private String username;

    @Column(nullable = false)
    private String email;

    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @Column(name = "date_of_birth", nullable = false)
    private LocalDate dateOfBirth;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Gender gender;

    /** IANA time zone id of the user's browser; reading times and reminders are in this zone. */
    @Column(name = "time_zone", nullable = false, length = 60)
    private String timeZone;

    /**
     * Unused since login moved to the shared identity provider. The column stays NOT NULL in existing
     * databases, so new rows get an impossible hash; it can be dropped in a later cleanup.
     */
    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AppUser() {
        // for JPA
    }

    private static final String NO_PASSWORD = "!external";

    public AppUser(String externalId, String email, String fullName, LocalDate dateOfBirth, Gender gender,
                   String timeZone) {
        this.externalId = externalId;
        this.username = email.toLowerCase();
        this.email = email;
        this.fullName = fullName;
        this.dateOfBirth = dateOfBirth;
        this.gender = gender;
        this.timeZone = timeZone;
        this.passwordHash = NO_PASSWORD;
        this.active = true;
    }

    public Long getId() { return id; }
    public String getExternalId() { return externalId; }
    public String getUsername() { return username; }
    public String getEmail() { return email; }
    public String getFullName() { return fullName; }
    public LocalDate getDateOfBirth() { return dateOfBirth; }
    public Gender getGender() { return gender; }
    public String getTimeZone() { return timeZone; }
    public boolean isActive() { return active; }

    public ZoneId zone() { return ZoneId.of(timeZone); }

    public void setTimeZone(String timeZone) { this.timeZone = timeZone; }
    public void setExternalId(String externalId) { this.externalId = externalId; }

    /** Follows an email change at the identity provider (reminders and results go to this address). */
    public void changeEmail(String newEmail) {
        this.email = newEmail;
        this.username = newEmail.toLowerCase();
    }
    /** Puts the profile back to the given values (the Demo account is reset every night). */
    public void resetProfile(String fullName, LocalDate dateOfBirth, Gender gender, String timeZone) {
        this.fullName = fullName;
        this.dateOfBirth = dateOfBirth;
        this.gender = gender;
        this.timeZone = timeZone;
    }

    public void setActive(boolean active) { this.active = active; }
}
