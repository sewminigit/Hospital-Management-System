package com.hms.security;

import com.hms.auth.*;
import com.hms.auth.dto.LoginRequest;
import com.hms.auth.repository.RefreshTokenFamilyRepository;
import com.hms.identity.IdentitySecurityService;
import com.hms.identity.entity.*;
import com.hms.identity.repository.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.Random.class)
class AuthenticationSecurityIntegrationTests {
    private static final String KEY_PASSWORD = "test-keystore-only";
    private static final Path KEYSTORE = keyStore();
    @Autowired AuthenticationService authentication;
    @Autowired LoginRateLimiter rateLimiter;
    @Autowired JwtDecoder decoder;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired RefreshTokenFamilyRepository families;
    @Autowired PasswordEncoder passwords;
    @Autowired IdentitySecurityService identitySecurity;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;

    @DynamicPropertySource static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv().getOrDefault("TEST_DATABASE_URL", "jdbc:postgresql://localhost:55432/hms_auth_test"));
        registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("TEST_DATABASE_USERNAME", "hms_test"));
        registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("TEST_DATABASE_PASSWORD", ""));
        registry.add("app.security.jwt.keystore-path", () -> KEYSTORE.toString());
        registry.add("app.security.jwt.keystore-password", () -> KEY_PASSWORD);
        registry.add("app.security.jwt.key-password", () -> KEY_PASSWORD);
        registry.add("app.security.jwt.access-ttl", () -> "PT1S");
        registry.add("app.security.jwt.refresh-idle-ttl", () -> "PT5M");
        registry.add("app.security.jwt.refresh-absolute-ttl", () -> "PT1H");
        registry.add("app.security.bootstrap.enabled", () -> "false");
    }

    @BeforeEach void clean() { jdbc.update("delete from security_audit_events"); jdbc.update("delete from refresh_tokens"); jdbc.update("delete from refresh_token_families"); jdbc.update("delete from staff"); jdbc.update("delete from user_roles"); jdbc.update("delete from users"); }

    @Test void acceptsValidJwtAndRejectsMalformedInvalidSignatureAndExpiredJwt() throws Exception {
        var login = login(RoleName.ADMIN); assertDoesNotThrow(() -> decoder.decode(login.response().accessToken()));
        String[] compact = login.response().accessToken().split("\\.");
        String tampered = compact[0] + "." + compact[1] + "." + (compact[2].charAt(0) == 'a' ? "b" : "a") + compact[2].substring(1);
        assertThrows(Exception.class, () -> decoder.decode(tampered));
        assertThrows(Exception.class, () -> decoder.decode("malformed.jwt.value"));
        Thread.sleep(1200); assertThrows(Exception.class, () -> decoder.decode(login.response().accessToken()));
    }

    @Test void rotatesRefreshTokensAndRevokesOnlyReusedFamily() {
        var first = login(RoleName.ADMIN); var second = login(RoleName.ADMIN);
        var rotated = authentication.refresh(first.refreshToken(), "127.0.0.1");
        assertNotEquals(first.refreshToken(), rotated.refreshToken());
        assertThrows(AuthFailureException.class, () -> authentication.refresh(first.refreshToken(), "127.0.0.1"));
        UUID firstFamily = familyIdFor(first.response().user().id());
        UUID secondFamily = familyIdFor(second.response().user().id());
        assertFalse(families.isActiveForUser(firstFamily, first.response().user().id()));
        assertTrue(families.isActiveForUser(secondFamily, second.response().user().id()));
    }

    @Test void concurrentRefreshAllowsAtMostOneAndRevokesFamilyOnReuse() throws Exception {
        var login = login(RoleName.ADMIN); var pool = Executors.newFixedThreadPool(2); var gate = new CountDownLatch(1);
        Callable<Boolean> task = () -> { gate.await(); try { authentication.refresh(login.refreshToken(), "127.0.0.1"); return true; } catch (AuthFailureException expected) { return false; } };
        var one = pool.submit(task); var two = pool.submit(task); gate.countDown(); boolean a = one.get(10, TimeUnit.SECONDS); boolean b = two.get(10, TimeUnit.SECONDS); pool.shutdownNow();
        assertNotEquals(a, b); UUID family = familyIdFor(login.response().user().id()); assertFalse(families.isActiveForUser(family, login.response().user().id()));
    }

    @Test void logoutDisabledAccountAndPasswordChangeInvalidateSessions() throws Exception {
        var loggedIn = login(RoleName.ADMIN); UUID family = familyIdFor(loggedIn.response().user().id());
        authentication.logout(loggedIn.refreshToken(), "127.0.0.1"); assertFalse(families.isActiveForUser(family, loggedIn.response().user().id())); assertThrows(AuthFailureException.class, () -> authentication.refresh(loggedIn.refreshToken(), "127.0.0.1"));
        var disabled = login(RoleName.DOCTOR); jdbc.update("update users set enabled = false where id = ?", disabled.response().user().id()); assertThrows(AuthFailureException.class, () -> authentication.refresh(disabled.refreshToken(), "127.0.0.1"));
        var changed = login(RoleName.NURSE); UUID changedFamily = familyIdFor(changed.response().user().id()); identitySecurity.changePassword(changed.response().user().id(), "synthetic-test-password-change"); assertFalse(families.isActiveForUser(changedFamily, changed.response().user().id()));
        mvc.perform(get("/v1/dashboard").header("Authorization", "Bearer " + changed.response().accessToken())).andExpect(status().isUnauthorized());
    }

    @Test void rejectsIdleAndAbsoluteExpiredRefreshFamilies() {
        var idleExpired = login(RoleName.RECEPTIONIST);
        UUID idleFamily = familyIdFor(idleExpired.response().user().id());
        jdbc.update("update refresh_token_families set idle_expires_at = CURRENT_TIMESTAMP - interval '1 second' where id = ?", idleFamily);
        assertThrows(AuthFailureException.class, () -> authentication.refresh(idleExpired.refreshToken(), "127.0.0.1"));

        var absoluteExpired = login(RoleName.BILLING_STAFF);
        UUID absoluteFamily = familyIdFor(absoluteExpired.response().user().id());
        jdbc.update("update refresh_token_families set idle_expires_at = CURRENT_TIMESTAMP - interval '2 seconds', absolute_expires_at = CURRENT_TIMESTAMP - interval '1 second' where id = ?", absoluteFamily);
        assertThrows(AuthFailureException.class, () -> authentication.refresh(absoluteExpired.refreshToken(), "127.0.0.1"));
    }

    @Test void enforcesRolesCsrfCorsAndRateLimit() throws Exception {
        for (RoleName role : RoleName.values()) mvc.perform(get("/v1/dashboard").with(user(role.name().toLowerCase()).roles(role.name()))).andExpect(status().isOk());
        mvc.perform(get("/v1/dashboard/admin").with(user("admin").roles("ADMIN"))).andExpect(status().isOk());
        for (RoleName role : List.of(RoleName.DOCTOR, RoleName.NURSE, RoleName.RECEPTIONIST, RoleName.BILLING_STAFF)) mvc.perform(get("/v1/dashboard/admin").with(user(role.name().toLowerCase()).roles(role.name()))).andExpect(status().isForbidden());
        mvc.perform(post("/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"synthetic@invalid.test\",\"password\":\"invalid\"}")).andExpect(status().isForbidden());
        mvc.perform(options("/v1/auth/login").header("Origin", "http://localhost:5173").header("Access-Control-Request-Method", "POST")).andExpect(status().isOk());
        mvc.perform(options("/v1/auth/login").header("Origin", "http://evil.example").header("Access-Control-Request-Method", "POST")).andExpect(status().isForbidden());
        String key = "rate-test-" + UUID.randomUUID(); for (int i = 0; i < 5; i++) assertTrue(rateLimiter.allow(key)); assertFalse(rateLimiter.allow(key));
    }

    private AuthenticationService.AuthenticationResult login(RoleName role) { Role dbRole = roles.findByName(role).orElseThrow(); String email = UUID.randomUUID() + "@synthetic.test"; User synthetic = users.save(new User(email, passwords.encode("synthetic-test-password"), Set.of(dbRole))); return authentication.login(new LoginRequest(synthetic.getEmail(), "synthetic-test-password"), "127.0.0.1"); }
    private UUID familyIdFor(UUID userId) { return UUID.fromString(jdbc.queryForObject("select id::text from refresh_token_families where user_id = ?", String.class, userId)); }
    private static Path keyStore() { try { Path path = Files.createTempFile("hms-auth-test-", ".p12"); Files.delete(path); String keytool = Path.of(System.getProperty("java.home"), "bin", "keytool").toString(); Process process = new ProcessBuilder(keytool, "-genkeypair", "-alias", "hms-jwt", "-keyalg", "RSA", "-keysize", "2048", "-storetype", "PKCS12", "-keystore", path.toString(), "-storepass", KEY_PASSWORD, "-keypass", KEY_PASSWORD, "-dname", "CN=HMS Test", "-validity", "1", "-noprompt").start(); if (process.waitFor() != 0) throw new IllegalStateException("Test key generation failed"); return path; } catch (Exception error) { throw new IllegalStateException(error); } }
}
