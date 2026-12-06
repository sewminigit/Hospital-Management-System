package com.hms;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:hms-production;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=production_test",
        "spring.datasource.password=synthetic-db-password",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "server.forward-headers-strategy=native",
        "app.security.trusted-proxy-pattern=10\\..*",
        "app.security.cors.allowed-origins=https://app.example.test"
})
@ActiveProfiles("prod")
@AutoConfigureMockMvc
class ProductionProfileIntegrationTests {
    private static final String PASSWORD = "synthetic-test-password";
    private static final Path KEYSTORE = createKeyStore();

    @Autowired MockMvc mockMvc;

    @DynamicPropertySource
    static void productionProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.username", () -> "production_test");
        registry.add("spring.datasource.password", () -> "synthetic-db-password");
        registry.add("app.security.jwt.keystore-path", () -> KEYSTORE.toString());
        registry.add("app.security.jwt.keystore-password", () -> PASSWORD);
        registry.add("app.security.jwt.key-alias", () -> "hms-jwt");
        registry.add("app.security.jwt.key-password", () -> PASSWORD);
        registry.add("app.security.jwt.issuer", () -> "https://api.example.test");
        registry.add("app.security.jwt.audience", () -> "hms-api");
        registry.add("app.security.jwt.cookie-secure", () -> "true");
        registry.add("app.security.production.trusted-proxy-pattern", () -> "10\\..*");
    }

    @Test void productionStartsWithSyntheticCredentialsAndHidesDocumentationAndSensitiveActuatorEndpoints() throws Exception {
        mockMvc.perform(get("/swagger-ui.html")).andExpect(status().is4xxClientError());
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().is4xxClientError());
        mockMvc.perform(get("/actuator/env")).andExpect(status().is4xxClientError());
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test void productionAllowsConfiguredHttpsOriginAndRejectsOtherOrigins() throws Exception {
        mockMvc.perform(options("/v1/auth/login").header("Origin", "https://app.example.test").header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk());
        mockMvc.perform(options("/v1/auth/login").header("Origin", "https://untrusted.example.test").header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }

    private static Path createKeyStore() {
        try {
            Path path = Files.createTempFile("hms-production-test-jwt-", ".p12");
            Files.delete(path);
            String keytool = Path.of(System.getProperty("java.home"), "bin", "keytool").toString();
            Process process = new ProcessBuilder(keytool, "-genkeypair", "-alias", "hms-jwt", "-keyalg", "RSA", "-keysize", "2048", "-storetype", "PKCS12", "-keystore", path.toString(), "-storepass", PASSWORD, "-keypass", PASSWORD, "-dname", "CN=HMS Production Test", "-validity", "1", "-noprompt").redirectErrorStream(true).start();
            if (process.waitFor() != 0) throw new IllegalStateException("Test keystore generation failed.");
            return path;
        } catch (Exception exception) { throw new IllegalStateException(exception); }
    }
}
