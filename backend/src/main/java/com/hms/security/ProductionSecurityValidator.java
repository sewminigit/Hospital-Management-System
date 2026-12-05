package com.hms.security;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.EnvironmentAware;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.net.URI;

/** Fails fast when the production profile is configured with development-safe defaults. */
@Component
@Profile("prod")
public final class ProductionSecurityValidator implements SmartInitializingSingleton, EnvironmentAware {
    private final SecurityProperties properties;
    private Environment environment;

    public ProductionSecurityValidator(SecurityProperties properties) { this.properties = properties; }

    @Override public void setEnvironment(Environment environment) { this.environment = environment; }
    @Override public void afterSingletonsInstantiated() { validate(properties, environment); }

    static void validate(SecurityProperties properties, Environment environment) {
        require(properties.jwt().cookieSecure(), "Production requires secure authentication cookies.");
        require(!properties.bootstrap().enabled() || environment.getProperty("provision-admin", Boolean.class, false), "Production administrator bootstrap must remain disabled.");
        requireText(environment.getProperty("spring.datasource.url"), "Production requires DATABASE_URL.");
        requireText(environment.getProperty("spring.datasource.username"), "Production requires DATABASE_USERNAME.");
        requireText(environment.getProperty("spring.datasource.password"), "Production requires DATABASE_PASSWORD.");
        requireText(properties.jwt().keystorePath(), "Production requires APP_SECURITY_JWT_KEYSTORE_PATH.");
        requireText(properties.jwt().keystorePassword(), "Production requires APP_SECURITY_JWT_KEYSTORE_PASSWORD.");
        requireText(properties.jwt().keyAlias(), "Production requires APP_SECURITY_JWT_KEY_ALIAS.");
        requireText(properties.jwt().keyPassword(), "Production requires APP_SECURITY_JWT_KEY_PASSWORD.");
        requireText(properties.jwt().issuer(), "Production requires APP_SECURITY_JWT_ISSUER.");
        requireText(properties.jwt().audience(), "Production requires APP_SECURITY_JWT_AUDIENCE.");
        validateOrigins(properties.cors().allowedOrigins());
        validateForwardHeaders(properties, environment);
    }

    private static void validateOrigins(String origins) {
        if (origins == null || origins.isBlank()) return; // Same-origin deployment has no CORS requirement.
        for (String raw : origins.split(",")) {
            String origin = raw.trim();
            requireText(origin, "Production CORS origins must not be blank.");
            require(!origin.contains("*"), "Wildcard CORS origins are forbidden when credentials are enabled.");
            try {
                URI uri = URI.create(origin);
                require("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getPath().isEmpty() && uri.getQuery() == null && uri.getFragment() == null,
                        "Production CORS origins must be explicit HTTPS origins.");
            } catch (IllegalArgumentException exception) {
                throw new IllegalStateException("Production CORS origin is invalid.", exception);
            }
        }
    }

    private static void validateForwardHeaders(SecurityProperties properties, Environment environment) {
        String strategy = environment.getProperty("server.forward-headers-strategy", "none");
        boolean directTls = environment.getProperty("server.ssl.enabled", Boolean.class, false);
        String trustedProxy = properties.production().trustedProxyPattern();
        if (!"none".equalsIgnoreCase(strategy)) {
            require("native".equalsIgnoreCase(strategy), "Production forwarded headers must use Tomcat native handling.");
            requireText(trustedProxy, "Trusted proxy pattern is required when forwarded headers are enabled.");
        }
        if (properties.production().httpsRequired()) {
            require(directTls || ("native".equalsIgnoreCase(strategy) && trustedProxy != null && !trustedProxy.isBlank()),
                    "Production requires direct TLS or a configured trusted reverse proxy.");
        }
    }

    private static void requireBlankDisabled(boolean value, String message) { require(!value, message); }
    private static void requireText(String value, String message) { require(value != null && !value.isBlank(), message); }
    private static void require(boolean condition, String message) { if (!condition) throw new IllegalStateException(message); }
}
