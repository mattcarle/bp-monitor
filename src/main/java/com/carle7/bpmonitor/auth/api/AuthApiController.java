package com.carle7.bpmonitor.auth.api;

import jakarta.validation.Valid;
import com.carle7.bpmonitor.auth.AccountService;
import com.carle7.bpmonitor.auth.api.Dtos.ApiMessage;
import com.carle7.bpmonitor.auth.api.Dtos.ForgotPasswordRequest;
import com.carle7.bpmonitor.auth.api.Dtos.RegisterRequest;
import com.carle7.bpmonitor.auth.api.Dtos.ResetPasswordRequest;
import com.carle7.bpmonitor.auth.api.Dtos.SessionStatus;
import com.carle7.bpmonitor.auth.api.Dtos.TokenValidity;
import com.carle7.bpmonitor.auth.api.Dtos.UserInfo;
import com.carle7.bpmonitor.auth.api.Dtos.VerifyRequest;
import com.carle7.bpmonitor.user.AppUserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public authentication endpoints. Login and logout (POST /api/auth/login, /api/auth/logout)
 * are handled by Spring Security itself - see SecurityConfig.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthApiController {

    private final AccountService accounts;
    private final AppUserRepository users;

    public AuthApiController(AccountService accounts, AppUserRepository users) {
        this.accounts = accounts;
        this.users = users;
    }

    @GetMapping("/status")
    public SessionStatus status(Authentication authentication) {
        UserInfo user = authentication == null ? null
                : users.findByUsername(authentication.getName()).map(UserInfo::of).orElse(null);
        return new SessionStatus(user);
    }

    @PostMapping("/register")
    public ResponseEntity<ApiMessage> register(@Valid @RequestBody RegisterRequest request) {
        accounts.register(request);
        // Same response whether or not the address already had an account.
        return ResponseEntity.accepted().body(new ApiMessage(
                "If that address can be registered, we've sent a verification link to it."));
    }

    @PostMapping("/verify")
    public ResponseEntity<ApiMessage> verify(@Valid @RequestBody VerifyRequest request) {
        if (!accounts.verifyEmail(request.token())) {
            return ResponseEntity.badRequest().body(new ApiMessage("This verification link is invalid or has expired."));
        }
        return ResponseEntity.ok(new ApiMessage("Your account is now active."));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiMessage> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        if (!accounts.requestPasswordReset(request.email())) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiMessage("No user found"));
        }
        return ResponseEntity.ok(new ApiMessage("We've sent a password reset link to " + request.email().trim() + "."));
    }

    @GetMapping("/reset-password/validate")
    public TokenValidity validateResetToken(@RequestParam String token) {
        return new TokenValidity(accounts.isResetTokenValid(token));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiMessage> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        if (!accounts.resetPassword(request.token(), request.password())) {
            return ResponseEntity.badRequest().body(new ApiMessage("This password reset link is invalid or has expired."));
        }
        return ResponseEntity.ok(new ApiMessage("Your password has been updated."));
    }
}
