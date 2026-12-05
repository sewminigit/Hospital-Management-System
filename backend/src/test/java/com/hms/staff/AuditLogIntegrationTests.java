package com.hms.staff;

import com.hms.auth.AuthenticationService;
import com.hms.auth.dto.LoginRequest;
import com.hms.identity.entity.Role;
import com.hms.identity.entity.RoleName;
import com.hms.identity.entity.User;
import com.hms.identity.repository.RoleRepository;
import com.hms.identity.repository.UserRepository;
import com.hms.security.SecurityAuditService;
import com.hms.security.repository.SecurityAuditEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuditLogIntegrationTests {
    private static final String KEY_PASSWORD = "test-keystore-only";
    private static final String PASSWORD = "synthetic-audit-password";
    private static final Path KEYSTORE = keyStore();

    @Autowired AuthenticationService authentication;
    @Autowired SecurityAuditService audit;
    @Autowired SecurityAuditEventRepository events;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired PasswordEncoder passwords;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;

    @DynamicPropertySource static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv().getOrDefault("TEST_DATABASE_URL", "jdbc:postgresql://localhost:55432/hms_auth_test"));
        registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("TEST_DATABASE_USERNAME", "hms_test"));
        registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("TEST_DATABASE_PASSWORD", ""));
        registry.add("app.security.jwt.keystore-path", () -> KEYSTORE.toString());
        registry.add("app.security.jwt.keystore-password", () -> KEY_PASSWORD);
        registry.add("app.security.jwt.key-password", () -> KEY_PASSWORD);
        registry.add("app.security.jwt.access-ttl", () -> "PT10M");
        registry.add("app.security.jwt.refresh-idle-ttl", () -> "PT5M");
        registry.add("app.security.jwt.refresh-absolute-ttl", () -> "PT1H");
        registry.add("app.security.bootstrap.enabled", () -> "false");
    }

    @BeforeEach void clean() {
        events.deleteAll();
        jdbc.update("delete from refresh_tokens");
        jdbc.update("delete from refresh_token_families");
        jdbc.update("delete from staff");
        jdbc.update("delete from departments");
        jdbc.update("delete from user_roles");
        users.deleteAll();
    }

    @Test void rejectsNonAdminAccessToAuditEvents() throws Exception {
        var doctor = user(RoleName.DOCTOR);
        mvc.perform(get("/v1/admin/audit-events").header("Authorization", bearer(doctor)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test void sanitizesSensitiveDetailsAndReturnsRecordedActorAndTarget() throws Exception {
        var admin = user(RoleName.ADMIN);
        var target = user(RoleName.DOCTOR);
        audit.record(admin, target, "PASSWORD_RESET", "SUCCESS", null, "password=must-not-leave-server");

        mvc.perform(get("/v1/admin/audit-events").header("Authorization", bearer(admin)).param("eventType", "PASSWORD_RESET"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].actor.email").value(admin.getEmail()))
                .andExpect(jsonPath("$.content[0].target.email").value(target.getEmail()))
                .andExpect(jsonPath("$.content[0].details").value("Sensitive details redacted."))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("must-not-leave-server"))));
    }

    @Test void filtersByTypeOutcomeAndDateAndUsesStableNewestFirstPagination() throws Exception {
        var admin = user(RoleName.ADMIN);
        Instant base = Instant.parse("2026-01-01T00:00:00Z");
        insert(admin, "OLDER", "SUCCESS", "older", base.plusSeconds(10));
        insert(admin, "FILTERED", "FAILURE", "failure", base.plusSeconds(20));
        insert(admin, "FILTERED", "SUCCESS", "newer", base.plusSeconds(30));

        mvc.perform(get("/v1/admin/audit-events").header("Authorization", bearer(admin)).param("eventType", "FILTERED").param("outcome", "SUCCESS").param("from", base.plusSeconds(25).toString()).param("to", base.plusSeconds(35).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].details").value("newer"));

        mvc.perform(get("/v1/admin/audit-events").header("Authorization", bearer(admin)).param("eventType", "FILTERED").param("size", "1").param("page", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].details").value("newer"));
        mvc.perform(get("/v1/admin/audit-events").header("Authorization", bearer(admin)).param("eventType", "FILTERED").param("size", "1").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].details").value("failure"));
    }

    @Test void paginatesFilteredAuditEventsWithAccurateTotals() throws Exception {
        var admin = user(RoleName.ADMIN); Instant base = Instant.parse("2026-02-01T00:00:00Z");
        for (int i = 0; i < 45; i++) insert(admin, "PAGED", "SUCCESS", "event-" + i, base.plusSeconds(i));
        mvc.perform(get("/v1/admin/audit-events").header("Authorization", bearer(admin)).param("eventType", "PAGED").param("size", "20").param("page", "0"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(45)).andExpect(jsonPath("$.totalPages").value(3)).andExpect(jsonPath("$.content.length()").value(20)).andExpect(jsonPath("$.content[0].details").value("event-44"));
        mvc.perform(get("/v1/admin/audit-events").header("Authorization", bearer(admin)).param("eventType", "PAGED").param("size", "20").param("page", "2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(5)).andExpect(jsonPath("$.content[0].details").value("event-4"));
    }

    private void insert(User actor, String type, String outcome, String details, Instant createdAt) {
        jdbc.update("insert into security_audit_events (id, user_id, actor_user_id, event_type, outcome, details, created_at) values (?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID(), actor.getId(), actor.getId(), type, outcome, details, Timestamp.from(createdAt));
    }

    private User user(RoleName role) {
        Role dbRole = roles.findByName(role).orElseThrow();
        return users.save(new User(UUID.randomUUID() + "@synthetic.test", passwords.encode(PASSWORD), Set.of(dbRole)));
    }

    private String bearer(User user) {
        return "Bearer " + authentication.login(new LoginRequest(user.getEmail(), PASSWORD), "127.0.0.1").response().accessToken();
    }

    private static Path keyStore() {
        try {
            Path path = Files.createTempFile("hms-audit-test-", ".p12");
            Files.delete(path);
            String keytool = Path.of(System.getProperty("java.home"), "bin", "keytool").toString();
            Process process = new ProcessBuilder(keytool, "-genkeypair", "-alias", "hms-jwt", "-keyalg", "RSA", "-keysize", "2048", "-storetype", "PKCS12", "-keystore", path.toString(), "-storepass", KEY_PASSWORD, "-keypass", KEY_PASSWORD, "-dname", "CN=HMS Test", "-validity", "1", "-noprompt").start();
            if (process.waitFor() != 0) throw new IllegalStateException("Test key generation failed");
            return path;
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }
}
