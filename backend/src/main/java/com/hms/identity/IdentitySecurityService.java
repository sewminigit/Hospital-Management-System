package com.hms.identity;

import com.hms.auth.repository.RefreshTokenFamilyRepository;
import com.hms.identity.repository.UserRepository;
import com.hms.security.SecurityAuditService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.UUID;

@Service
public class IdentitySecurityService {
    private final UserRepository users; private final RefreshTokenFamilyRepository families; private final PasswordEncoder passwords; private final SecurityAuditService audit;
    public IdentitySecurityService(UserRepository users, RefreshTokenFamilyRepository families, PasswordEncoder passwords, SecurityAuditService audit) { this.users = users; this.families = families; this.passwords = passwords; this.audit = audit; }
    @Transactional public void changePassword(UUID userId, String rawPassword) { var user = users.findById(userId).orElseThrow(); user.completePasswordChange(passwords.encode(rawPassword)); families.revokeActiveForPasswordChange(userId, Instant.now()); audit.record(user, "PASSWORD_CHANGE", "SUCCESS", null, "active refresh sessions revoked"); }
}
