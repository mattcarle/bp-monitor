package com.carle7.bpmonitor.user;

import com.carle7.bpmonitor.demo.DemoAccount;
import com.carle7.bpmonitor.auth.api.ApiException;
import com.carle7.bpmonitor.auth.api.Dtos.UserInfo;
import com.carle7.bpmonitor.config.AppProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;

@RestController
@RequestMapping("/api/me")
public class UserController {

    public record TimeZoneRequest(@NotBlank String timeZone) {
    }

    /** What this app needs to know about someone, beyond what the identity provider holds (name and email). */
    public record ProfileRequest(
            @NotBlank(message = "Full name is required")
            @Size(max = 150, message = "Full name is too long") String fullName,
            @NotNull(message = "Date of birth is required")
            @Past(message = "Date of birth must be in the past") LocalDate dateOfBirth,
            @NotNull(message = "Gender is required") Gender gender,
            /** IANA id reported by the browser; optional. */
            @Size(max = 60) String timeZone) {
    }

    private final AppUserRepository users;
    private final AppProperties props;
    private final DemoAccount demo;

    public UserController(AppUserRepository users, AppProperties props, DemoAccount demo) {
        this.demo = demo;
        this.users = users;
        this.props = props;
    }

    @GetMapping
    public UserInfo me(Authentication authentication) {
        return UserInfo.of(profileOf(authentication), demo.isDemo(profileOf(authentication)));
    }

    /**
     * First-time setup: someone with an account at the identity provider (and a verified email) but no profile here
     * creates one. Their id and email come from the verified login, never from the request.
     */
    @PostMapping("/profile")
    @Transactional
    public ResponseEntity<UserInfo> createProfile(@AuthenticationPrincipal OidcUser identity,
                                                  @Valid @RequestBody ProfileRequest request) {
        if (identity == null || identity.getEmail() == null || identity.getEmail().isBlank()
                || !Boolean.TRUE.equals(identity.getEmailVerified())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Your email address must be verified first.");
        }
        if (users.findByExternalId(identity.getSubject()).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "You already have a profile.");
        }
        String email = identity.getEmail().trim();
        if (users.findByEmail(email).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "A profile already exists for this email address.");
        }
        AppUser user = users.saveAndFlush(new AppUser(identity.getSubject(), email, request.fullName().trim(),
                request.dateOfBirth(), request.gender(), resolveZone(request.timeZone())));
        return ResponseEntity.status(HttpStatus.CREATED).body(UserInfo.of(user, demo.isDemo(user)));
    }

    /** The SPA reports the browser's time zone, so reminders and "missing" follow the user when they travel. */
    @PutMapping("/time-zone")
    @Transactional
    public ResponseEntity<Void> timeZone(Authentication authentication, @Valid @RequestBody TimeZoneRequest request) {
        try {
            ZoneId zone = ZoneId.of(request.timeZone());
            AppUser user = profileOf(authentication);
            user.setTimeZone(zone.getId());
        } catch (DateTimeException e) {
            return ResponseEntity.badRequest().build();
        }
        return ResponseEntity.noContent().build();
    }

    /** The caller's profile; someone who is logged in but hasn't created one yet gets a 404, not an error page. */
    private AppUser profileOf(Authentication authentication) {
        return users.findByExternalId(authentication.getName())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "You have not set up your profile yet."));
    }

    private String resolveZone(String requested) {
        if (requested != null && !requested.isBlank()) {
            try {
                return ZoneId.of(requested).getId();
            } catch (DateTimeException e) {
                // fall through to the default
            }
        }
        return props.defaultTimeZone();
    }
}
