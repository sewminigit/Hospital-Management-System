package com.hms.security;
import com.hms.identity.entity.User; import com.hms.security.entity.SecurityAuditEvent; import com.hms.security.repository.SecurityAuditEventRepository; import org.springframework.stereotype.Service;
@Service public class SecurityAuditService {
    private final SecurityAuditEventRepository repository; public SecurityAuditService(SecurityAuditEventRepository repository) { this.repository = repository; }
    public void record(User actor, String type, String outcome, String ip, String details) { record(actor, null, type, outcome, ip, details); }
    public void record(User actor, User target, String type, String outcome, String ip, String details) { repository.save(new SecurityAuditEvent(actor, target, type, outcome, ip, details)); }
}
