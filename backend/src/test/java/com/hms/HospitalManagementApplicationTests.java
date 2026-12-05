package com.hms;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import java.nio.file.Files;
import java.nio.file.Path;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:hms;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
})
class HospitalManagementApplicationTests {
    private static final String TEST_KEY_PASSWORD = "test-keystore-only";
    private static final Path TEST_KEYSTORE = createKeyStore();

    @DynamicPropertySource
    static void jwtProperties(DynamicPropertyRegistry registry) {
        registry.add("app.security.jwt.keystore-path", () -> TEST_KEYSTORE.toString());
        registry.add("app.security.jwt.keystore-password", () -> TEST_KEY_PASSWORD);
        registry.add("app.security.jwt.key-password", () -> TEST_KEY_PASSWORD);
    }

    @Test
    void contextLoads() {
    }

    private static Path createKeyStore() {
        try {
            Path path = Files.createTempFile("hms-test-jwt-", ".p12");
            Files.delete(path);
            String keytool = Path.of(System.getProperty("java.home"), "bin", "keytool").toString();
            Process process = new ProcessBuilder(keytool, "-genkeypair", "-alias", "hms-jwt", "-keyalg", "RSA", "-keysize", "2048", "-storetype", "PKCS12", "-keystore", path.toString(), "-storepass", TEST_KEY_PASSWORD, "-keypass", TEST_KEY_PASSWORD, "-dname", "CN=HMS Test", "-validity", "1", "-noprompt").redirectErrorStream(true).start();
            if (process.waitFor() != 0) throw new IllegalStateException("Test keystore generation failed.");
            return path;
        } catch (Exception exception) { throw new IllegalStateException(exception); }
    }
}
