package com.hms.security;

import com.hms.auth.AuthFailureException;
import com.hms.auth.AuthenticationService;
import com.hms.auth.dto.LoginRequest;
import com.hms.identity.entity.Role;
import com.hms.identity.entity.RoleName;
import com.hms.identity.entity.User;
import com.hms.identity.repository.RoleRepository;
import com.hms.identity.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class MandatoryPasswordSecurityIntegrationTests {
    private static final String KEY_PASSWORD = "test-keystore-only";
    private static final Path KEYSTORE = keyStore();

    @Autowired AuthenticationService authentication;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired PasswordEncoder passwords;
    @Autowired JwtDecoder decoder;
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
        jdbc.update("delete from security_audit_events");
        jdbc.update("delete from refresh_tokens");
        jdbc.update("delete from refresh_token_families");
        jdbc.update("delete from staff");
        jdbc.update("delete from user_roles");
        jdbc.update("delete from users");
    }

    @Test void mandatoryPasswordChangeBlocksBusinessApisUntilPasswordIsChanged() throws Exception {
        Role doctor = roles.findByName(RoleName.DOCTOR).orElseThrow();
        String temporaryPassword = "synthetic-temporary-password";
        String replacementPassword = "synthetic-replacement-password";
        User user = users.save(new User(UUID.randomUUID() + "@synthetic.test", passwords.encode(temporaryPassword), Set.of(doctor)));
        user.resetPasswordHash(passwords.encode(temporaryPassword));
        users.save(user);

        var pending = authentication.login(new LoginRequest(user.getEmail(), temporaryPassword), "127.0.0.1");
        assertTrue(pending.response().user().mustChangePassword());

        mvc.perform(get("/v1/dashboard").header("Authorization", "Bearer " + pending.response().accessToken()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));

        mvc.perform(post("/v1/auth/change-password").with(csrf())
                        .header("Authorization", "Bearer " + pending.response().accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"" + replacementPassword + "\"}"))
                .andExpect(status().isNoContent());

        assertDoesNotThrow(() -> decoder.decode(pending.response().accessToken()));
        assertEquals(1, jdbc.queryForObject("select count(*) from refresh_token_families where user_id = ? and revoked_at is not null and revocation_reason = 'password change'", Integer.class, user.getId()));
        assertThrows(AuthFailureException.class, () -> authentication.login(new LoginRequest(user.getEmail(), temporaryPassword), "127.0.0.1"));
        assertThrows(AuthFailureException.class, () -> authentication.refresh(pending.refreshToken(), "127.0.0.1"));
        mvc.perform(get("/v1/dashboard").header("Authorization", "Bearer " + pending.response().accessToken()))
                .andExpect(status().isUnauthorized());

        var fresh = authentication.login(new LoginRequest(user.getEmail(), replacementPassword), "127.0.0.1");
        assertFalse(fresh.response().user().mustChangePassword());
        assertEquals(List.of("DOCTOR"), fresh.response().user().roles());
        mvc.perform(get("/v1/dashboard").header("Authorization", "Bearer " + fresh.response().accessToken()))
                .andExpect(status().isOk());
    }

    private static Path keyStore() {
        try {
            Path path = Files.createTempFile("hms-mandatory-password-test-", ".p12");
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
