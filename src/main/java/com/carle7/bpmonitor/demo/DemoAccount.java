package com.carle7.bpmonitor.demo;

import com.carle7.bpmonitor.config.AppProperties;
import com.carle7.bpmonitor.user.AppUser;
import org.springframework.stereotype.Component;

import java.util.Locale;

/** Identifies the shared Demo account (the one the login page's "Log in as Demo" link signs in as). */
@Component
public class DemoAccount {

    private final String email;

    public DemoAccount(AppProperties props) {
        this.email = props.demo().email().trim().toLowerCase(Locale.ROOT);
    }

    public String email() {
        return email;
    }

    public boolean isDemo(AppUser user) {
        return user != null && user.getEmail() != null && user.getEmail().equalsIgnoreCase(email);
    }
}
