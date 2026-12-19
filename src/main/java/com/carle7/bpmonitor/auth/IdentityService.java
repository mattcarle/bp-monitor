package com.carle7.bpmonitor.auth;

import com.carle7.bpmonitor.user.AppUser;
import com.carle7.bpmonitor.user.AppUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Connects an account at the shared identity provider (the OIDC {@code sub}) to this app's own user row.
 * The app keeps its own profile (date of birth, gender, time zone, readings) keyed by that id.
 */
@Service
public class IdentityService {

    private final AppUserRepository users;

    public IdentityService(AppUserRepository users) {
        this.users = users;
    }

    /**
     * Finds the local user for a logged-in identity, called on every login.
     * <ul>
     *   <li>already linked by {@code subject}: returned, and its email follows a verified change at the IdP;</li>
     *   <li>not linked, but an existing local user has the same <em>verified</em> email and no link yet (a user from
     *       before the shared login existed): linked now;</li>
     *   <li>otherwise empty: the person has an account but no profile here yet (the SPA shows the first-time page).</li>
     * </ul>
     * An unverified email is never used to link, so nobody can take over a local profile by claiming its address.
     */
    @Transactional
    public Optional<AppUser> resolve(String subject, String email, boolean emailVerified) {
        Optional<AppUser> linked = users.findByExternalId(subject);
        if (linked.isPresent()) {
            AppUser user = linked.get();
            if (emailVerified && email != null && !email.isBlank() && !email.equalsIgnoreCase(user.getEmail())
                    && users.findByEmail(email).isEmpty()) {
                user.changeEmail(email.trim());
            }
            return linked;
        }
        if (!emailVerified || email == null || email.isBlank()) {
            return Optional.empty();
        }
        Optional<AppUser> sameEmail = users.findByEmail(email.trim());
        if (sameEmail.isPresent() && sameEmail.get().getExternalId() == null) {
            sameEmail.get().setExternalId(subject);
            return sameEmail;
        }
        return Optional.empty();
    }
}
