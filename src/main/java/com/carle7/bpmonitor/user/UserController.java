package com.carle7.bpmonitor.user;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import com.carle7.bpmonitor.auth.api.Dtos.UserInfo;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.DateTimeException;
import java.time.ZoneId;

@RestController
@RequestMapping("/api/me")
public class UserController {

    public record TimeZoneRequest(@NotBlank String timeZone) {
    }

    private final AppUserRepository users;

    public UserController(AppUserRepository users) {
        this.users = users;
    }

    @GetMapping
    public UserInfo me(Authentication authentication) {
        return UserInfo.of(users.findByUsername(authentication.getName()).orElseThrow());
    }

    /** The SPA reports the browser's time zone, so reminders and "missing" follow the user when they travel. */
    @PutMapping("/time-zone")
    @Transactional
    public ResponseEntity<Void> timeZone(Authentication authentication, @Valid @RequestBody TimeZoneRequest request) {
        try {
            ZoneId zone = ZoneId.of(request.timeZone());
            AppUser user = users.findByUsername(authentication.getName()).orElseThrow();
            user.setTimeZone(zone.getId());
        } catch (DateTimeException e) {
            return ResponseEntity.badRequest().build();
        }
        return ResponseEntity.noContent().build();
    }
}
