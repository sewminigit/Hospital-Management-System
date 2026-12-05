package com.hms.staff;

import com.hms.auth.AuthFailureException;
import com.hms.auth.AuthenticationService;
import com.hms.auth.dto.LoginRequest;
import com.hms.identity.entity.Role;
import com.hms.identity.entity.RoleName;
import com.hms.identity.entity.User;
import com.hms.identity.repository.RoleRepository;
import com.hms.identity.repository.UserRepository;
import com.hms.security.repository.SecurityAuditEventRepository;
import com.hms.staff.dto.StaffDtos.EnabledRequest;
import com.hms.staff.dto.StaffDtos.RolesRequest;
import com.hms.staff.entity.Department;
import com.hms.staff.entity.EmploymentStatus;
import com.hms.staff.entity.Staff;
import com.hms.staff.repository.DepartmentRepository;
import com.hms.staff.repository.StaffRepository;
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
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AdminAccountSecurityIntegrationTests {
    private static final String KEY_PASSWORD = "test-keystore-only";
    private static final String PASSWORD = "synthetic-account-password";
    private static final Path KEYSTORE = keyStore();

    @Autowired AuthenticationService authentication;
    @Autowired StaffManagementService service;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired StaffRepository staff;
    @Autowired DepartmentRepository departments;
    @Autowired SecurityAuditEventRepository events;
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
        events.deleteAll();
        jdbc.update("delete from refresh_tokens");
        jdbc.update("delete from refresh_token_families");
        staff.deleteAll();
        departments.deleteAll();
        jdbc.update("delete from user_roles");
        users.deleteAll();
    }

    @Test void rejectsDisablingOrRemovingAdminRoleFromFinalActiveAdministrator() {
        StaffAccount sole = account(RoleName.ADMIN);

        assertThrows(StaffManagementException.class, () -> service.enabled(sole.staff().getId(), new EnabledRequest(false), sole.user()));
        assertThrows(StaffManagementException.class, () -> service.roles(sole.staff().getId(), new RolesRequest(Set.of(RoleName.DOCTOR)), sole.user()));

        assertEquals(1, users.countByEnabledTrueAndRoles_Name(RoleName.ADMIN));
    }

    @Test void concurrentAdminDisablesLeaveAtLeastOneActiveAdministrator() throws Exception {
        StaffAccount first = account(RoleName.ADMIN);
        StaffAccount second = account(RoleName.ADMIN);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> one = pool.submit(disable(first, ready, start));
            Future<Boolean> two = pool.submit(disable(second, ready, start));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            boolean firstSucceeded = one.get(10, TimeUnit.SECONDS);
            boolean secondSucceeded = two.get(10, TimeUnit.SECONDS);
            assertNotEquals(firstSucceeded, secondSucceeded);
            assertEquals(1, users.countByEnabledTrueAndRoles_Name(RoleName.ADMIN));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test void concurrentAdminRoleRemovalsLeaveAtLeastOneActiveAdministrator() throws Exception {
        StaffAccount first = account(RoleName.ADMIN);
        StaffAccount second = account(RoleName.ADMIN);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> one = pool.submit(removeAdmin(first, ready, start));
            Future<Boolean> two = pool.submit(removeAdmin(second, ready, start));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            boolean firstSucceeded = one.get(10, TimeUnit.SECONDS);
            boolean secondSucceeded = two.get(10, TimeUnit.SECONDS);
            assertNotEquals(firstSucceeded, secondSucceeded);
            assertEquals(1, users.countByEnabledTrueAndRoles_Name(RoleName.ADMIN));

            long usersWithAdminRole = users.findAll().stream()
                    .filter(user -> user.getRoles().stream().anyMatch(role -> role.getName() == RoleName.ADMIN))
                    .count();
            assertEquals(1, usersWithAdminRole);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test void concurrentAdminDeactivationAndRoleRemovalLeaveConsistentState() throws Exception {
        StaffAccount first = account(RoleName.ADMIN);
        StaffAccount second = account(RoleName.ADMIN);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> deactivation = pool.submit(disable(first, ready, start));
            Future<Boolean> roleRemoval = pool.submit(removeAdmin(second, ready, start));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            boolean deactivationSucceeded = deactivation.get(10, TimeUnit.SECONDS);
            boolean roleRemovalSucceeded = roleRemoval.get(10, TimeUnit.SECONDS);
            assertNotEquals(deactivationSucceeded, roleRemovalSucceeded);
            assertEquals(1, users.countByEnabledTrueAndRoles_Name(RoleName.ADMIN));

            User refreshedFirst = users.findById(first.user().getId()).orElseThrow();
            User refreshedSecond = users.findById(second.user().getId()).orElseThrow();
            boolean firstIsActiveAdmin = refreshedFirst.isEnabled() && refreshedFirst.getRoles().stream().anyMatch(role -> role.getName() == RoleName.ADMIN);
            boolean secondIsActiveAdmin = refreshedSecond.isEnabled() && refreshedSecond.getRoles().stream().anyMatch(role -> role.getName() == RoleName.ADMIN);
            assertNotEquals(firstIsActiveAdmin, secondIsActiveAdmin);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test void deactivationRevokesTokensAndReactivationDoesNotRestoreSessions() throws Exception {
        User operator = user(RoleName.ADMIN);
        StaffAccount target = account(RoleName.DOCTOR);
        var admin = login(operator, PASSWORD);
        var existing = login(target.user(), PASSWORD);

        mvc.perform(patch("/v1/admin/staff/{id}/account/enabled", target.staff().getId()).with(csrf())
                        .header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isOk());

        assertRevoked(existing, target.user());
        mvc.perform(patch("/v1/admin/staff/{id}/account/enabled", target.staff().getId()).with(csrf())
                        .header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":true}"))
                .andExpect(status().isOk());

        assertThrows(AuthFailureException.class, () -> authentication.refresh(existing.refreshToken(), "127.0.0.1"));
        mvc.perform(get("/v1/dashboard").header("Authorization", bearer(existing))).andExpect(status().isUnauthorized());
        assertDoesNotThrow(() -> authentication.login(new LoginRequest(target.user().getEmail(), PASSWORD), "127.0.0.1"));
    }

    @Test void roleModificationRevokesTokensAndFreshLoginReturnsUpdatedRoles() throws Exception {
        User operator = user(RoleName.ADMIN);
        StaffAccount target = account(RoleName.DOCTOR);
        var admin = login(operator, PASSWORD);
        var existing = login(target.user(), PASSWORD);

        mvc.perform(put("/v1/admin/staff/{id}/account/roles", target.staff().getId()).with(csrf())
                        .header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON).content("{\"roles\":[\"NURSE\"]}"))
                .andExpect(status().isOk());

        assertRevoked(existing, target.user());
        var fresh = login(target.user(), PASSWORD);
        assertEquals(List.of("NURSE"), fresh.response().user().roles());
        mvc.perform(get("/v1/dashboard").header("Authorization", bearer(fresh))).andExpect(status().isOk());
    }

    @Test void administrativePasswordResetRevokesTokens() throws Exception {
        User operator = user(RoleName.ADMIN);
        StaffAccount target = account(RoleName.DOCTOR);
        var admin = login(operator, PASSWORD);
        var existing = login(target.user(), PASSWORD);
        String resetPassword = "synthetic-reset-password";

        mvc.perform(post("/v1/admin/staff/{id}/account/reset-password", target.staff().getId()).with(csrf())
                        .header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"" + resetPassword + "\"}"))
                .andExpect(status().isOk());

        assertRevoked(existing, target.user());
        assertThrows(AuthFailureException.class, () -> authentication.login(new LoginRequest(target.user().getEmail(), PASSWORD), "127.0.0.1"));
        assertTrue(login(target.user(), resetPassword).response().user().mustChangePassword());
    }

    @Test void nonAdminJwtCannotAccessAdministrativeApis() throws Exception {
        User doctor = user(RoleName.DOCTOR);
        var session = login(doctor, PASSWORD);

        mvc.perform(get("/v1/admin/dashboard").header("Authorization", bearer(session)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    private Callable<Boolean> disable(StaffAccount account, CountDownLatch ready, CountDownLatch start) {
        return () -> {
            ready.countDown();
            start.await();
            try {
                service.enabled(account.staff().getId(), new EnabledRequest(false), account.user());
                return true;
            } catch (StaffManagementException expected) {
                return false;
            }
        };
    }

    private Callable<Boolean> removeAdmin(StaffAccount account, CountDownLatch ready, CountDownLatch start) {
        return () -> {
            ready.countDown();
            start.await();
            try {
                service.roles(account.staff().getId(), new RolesRequest(Set.of(RoleName.DOCTOR)), account.user());
                return true;
            } catch (StaffManagementException expected) {
                return false;
            }
        };
    }

    private void assertRevoked(AuthenticationService.AuthenticationResult existing, User user) throws Exception {
        assertDoesNotThrow(() -> decoder.decode(existing.response().accessToken()));
        assertEquals(1, jdbc.queryForObject("select count(*) from refresh_token_families where user_id = ? and revoked_at is not null and revocation_reason = 'password change'", Integer.class, user.getId()));
        assertThrows(AuthFailureException.class, () -> authentication.refresh(existing.refreshToken(), "127.0.0.1"));
        mvc.perform(get("/v1/dashboard").header("Authorization", bearer(existing))).andExpect(status().isUnauthorized());
    }

    private StaffAccount account(RoleName role) {
        User user = user(role);
        Department department = departments.save(new Department("D" + UUID.randomUUID().toString().substring(0, 8), "Department " + UUID.randomUUID()));
        Staff member = new Staff("EMP-" + UUID.randomUUID().toString().substring(0, 8), "Synthetic", "User", user.getEmail(), "+94111234567", department, "Clinician", EmploymentStatus.ACTIVE, LocalDate.now());
        member.attachUser(user);
        return new StaffAccount(staff.save(member), user);
    }

    private User user(RoleName role) {
        Role dbRole = roles.findByName(role).orElseThrow();
        return users.save(new User(UUID.randomUUID() + "@synthetic.test", passwords.encode(PASSWORD), Set.of(dbRole)));
    }

    private AuthenticationService.AuthenticationResult login(User user, String password) {
        return authentication.login(new LoginRequest(user.getEmail(), password), "127.0.0.1");
    }

    private String bearer(AuthenticationService.AuthenticationResult session) {
        return "Bearer " + session.response().accessToken();
    }

    private static Path keyStore() {
        try {
            Path path = Files.createTempFile("hms-admin-account-security-test-", ".p12");
            Files.delete(path);
            String keytool = Path.of(System.getProperty("java.home"), "bin", "keytool").toString();
            Process process = new ProcessBuilder(keytool, "-genkeypair", "-alias", "hms-jwt", "-keyalg", "RSA", "-keysize", "2048", "-storetype", "PKCS12", "-keystore", path.toString(), "-storepass", KEY_PASSWORD, "-keypass", KEY_PASSWORD, "-dname", "CN=HMS Test", "-validity", "1", "-noprompt").start();
            if (process.waitFor() != 0) throw new IllegalStateException("Test key generation failed");
            return path;
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }

    private record StaffAccount(Staff staff, User user) { }
}
