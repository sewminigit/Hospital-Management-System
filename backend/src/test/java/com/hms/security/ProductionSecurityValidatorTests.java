package com.hms.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProductionSecurityValidatorTests {
    @Test void rejectsMissingProductionSecrets() {
        var valid = properties(true, "https://app.example.test", "10\\..*");
        var missingKeyStore = new SecurityProperties(new SecurityProperties.Jwt("", valid.jwt().keystorePassword(), valid.jwt().keyAlias(), valid.jwt().keyPassword(), valid.jwt().issuer(), valid.jwt().audience(), null, null, null, true), valid.bootstrap(), valid.cors(), valid.production());
        assertThrows(IllegalStateException.class, () -> ProductionSecurityValidator.validate(missingKeyStore, environment()));
    }

    @Test void rejectsInsecureCookieConfiguration() {
        var environment = environment();
        assertThrows(IllegalStateException.class, () -> ProductionSecurityValidator.validate(properties(false, "https://app.example.test", "10\\..*"), environment));
    }

    @Test void rejectsWildcardAndHttpCorsOrigins() {
        assertThrows(IllegalStateException.class, () -> ProductionSecurityValidator.validate(properties(true, "https://*.example.test", "10\\..*"), environment()));
        assertThrows(IllegalStateException.class, () -> ProductionSecurityValidator.validate(properties(true, "http://app.example.test", "10\\..*"), environment()));
    }

    @Test void acceptsSyntheticValidProductionConfiguration() {
        assertDoesNotThrow(() -> ProductionSecurityValidator.validate(properties(true, "https://app.example.test", "10\\..*"), environment()));
    }

    @Test void rejectsEnabledBootstrapWithoutExplicitProvisioningOption() {
        var properties = properties(true, "https://app.example.test", "10\\..*");
        var enabled = new SecurityProperties(properties.jwt(), new SecurityProperties.Bootstrap(true, "admin@example.test", "synthetic-password"), properties.cors(), properties.production());
        assertThrows(IllegalStateException.class, () -> ProductionSecurityValidator.validate(enabled, environment()));
    }

    @Test void allowsEnabledBootstrapOnlyWithExplicitProvisioningOption() {
        var properties = properties(true, "https://app.example.test", "10\\..*");
        var enabled = new SecurityProperties(properties.jwt(), new SecurityProperties.Bootstrap(true, "admin@example.test", "synthetic-password"), properties.cors(), properties.production());
        var environment = environment().withProperty("provision-admin", "");
        assertDoesNotThrow(() -> ProductionSecurityValidator.validate(enabled, environment));
    }

    private static MockEnvironment environment() {
        return new MockEnvironment()
                .withProperty("spring.datasource.url", "jdbc:h2:mem:production")
                .withProperty("spring.datasource.username", "production_test")
                .withProperty("spring.datasource.password", "synthetic-password")
                .withProperty("server.forward-headers-strategy", "native");
    }

    private static SecurityProperties properties(boolean secureCookie, String origins, String proxy) {
        return new SecurityProperties(
                new SecurityProperties.Jwt("synthetic.p12", "synthetic-password", "synthetic", "synthetic-password", "https://api.example.test", "hms-api", null, null, null, secureCookie),
                new SecurityProperties.Bootstrap(false, "", ""),
                new SecurityProperties.Cors(origins),
                new SecurityProperties.Production(true, proxy));
    }
}
