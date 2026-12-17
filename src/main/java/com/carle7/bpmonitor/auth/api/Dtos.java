package com.carle7.bpmonitor.auth.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.carle7.bpmonitor.user.AppUser;
import com.carle7.bpmonitor.user.Gender;

import java.time.LocalDate;
import java.util.Map;

/** Request / response bodies for the authentication API. */
public final class Dtos {

    public static final String EMAIL_REGEX = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$";
    static final int MIN_PASSWORD = 10;
    static final int MAX_PASSWORD = 72; // BCrypt ignores anything beyond 72 bytes
    static final String PASSWORD_MESSAGE =
            "Password must be between " + MIN_PASSWORD + " and " + MAX_PASSWORD + " characters";

    private Dtos() {
    }

    public record RegisterRequest(
            @NotBlank(message = "Email address is required")
            @Size(max = 254, message = "Email address is too long")
            @Pattern(regexp = EMAIL_REGEX, message = "User name must be a valid email address") String email,
            @NotBlank(message = "Password is required")
            @Size(min = MIN_PASSWORD, max = MAX_PASSWORD, message = PASSWORD_MESSAGE) String password,
            @NotBlank(message = "Full name is required")
            @Size(max = 150, message = "Full name is too long") String fullName,
            @NotNull(message = "Date of birth is required")
            @Past(message = "Date of birth must be in the past") LocalDate dateOfBirth,
            @NotNull(message = "Gender is required") Gender gender,
            /** IANA id reported by the browser; optional. */
            @Size(max = 60) String timeZone) {
    }

    public record VerifyRequest(@NotBlank(message = "Token is required") String token) {
    }

    public record ForgotPasswordRequest(
            @NotBlank(message = "Email address is required")
            @Pattern(regexp = EMAIL_REGEX, message = "Please enter a valid email address") String email) {
    }

    public record ResetPasswordRequest(
            @NotBlank(message = "Token is required") String token,
            @NotBlank(message = "Password is required")
            @Size(min = MIN_PASSWORD, max = MAX_PASSWORD, message = PASSWORD_MESSAGE) String password) {
    }

    public record ApiMessage(String message) {
    }

    public record ValidationError(String message, Map<String, String> fieldErrors) {
    }

    public record TokenValidity(boolean valid) {
    }

    public record UserInfo(String username, String email, String fullName, LocalDate dateOfBirth, Gender gender,
                           String timeZone) {
        public static UserInfo of(AppUser u) {
            return new UserInfo(u.getUsername(), u.getEmail(), u.getFullName(), u.getDateOfBirth(), u.getGender(),
                    u.getTimeZone());
        }
    }

    /** What the SPA needs on load: who (if anyone) is logged in. */
    public record SessionStatus(UserInfo user) {
    }
}
