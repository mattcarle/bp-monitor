package com.carle7.bpmonitor.auth.api;

import com.carle7.bpmonitor.user.AppUser;
import com.carle7.bpmonitor.user.Gender;

import java.time.LocalDate;
import java.util.Map;

/** Response bodies for the authentication API. */
public final class Dtos {

    public static final String EMAIL_REGEX = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$";

    private Dtos() {
    }

    public record ApiMessage(String message) {
    }

    public record ValidationError(String message, Map<String, String> fieldErrors) {
    }

    public record UserInfo(String username, String email, String fullName, LocalDate dateOfBirth, Gender gender,
                           String timeZone) {
        public static UserInfo of(AppUser u) {
            return new UserInfo(u.getUsername(), u.getEmail(), u.getFullName(), u.getDateOfBirth(), u.getGender(),
                    u.getTimeZone());
        }
    }

    /** Someone who is logged in at the identity provider but has no profile in this app yet. */
    public record PendingProfile(String email, String fullName) {
    }

    /** What the SPA needs on load: who is logged in (or still needs a profile), and where to manage the account. */
    public record SessionStatus(UserInfo user, PendingProfile pendingProfile, String accountUrl) {
    }

    /** Where to send the browser to also end the identity provider's session. */
    public record LogoutResult(String logoutUrl) {
    }
}
