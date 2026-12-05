package com.hms.auth;

import com.hms.identity.IdentitySecurityService;
import com.hms.identity.repository.UserRepository;
import com.hms.security.SecurityProperties;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Explicit non-web emergency reset command; credentials are supplied only through deployment secrets. */
@Component
final class AdministratorPasswordResetCommand implements ApplicationRunner {
    private final SecurityProperties properties; private final UserRepository users; private final IdentitySecurityService identity;
    AdministratorPasswordResetCommand(SecurityProperties properties, UserRepository users, IdentitySecurityService identity) { this.properties = properties; this.users = users; this.identity = identity; }
    @Override public void run(ApplicationArguments args) {
        if (!args.containsOption("reset-admin-password")) return;
        var bootstrap = properties.bootstrap();
        if (bootstrap.email() == null || bootstrap.email().isBlank() || bootstrap.password() == null || bootstrap.password().isBlank()) throw new IllegalStateException("Administrator reset requires non-empty deployment secret values.");
        var user = users.findByEmailIgnoreCase(bootstrap.email().trim()).orElseThrow(() -> new IllegalStateException("Administrator account was not found."));
        identity.changePassword(user.getId(), bootstrap.password());
    }
}
