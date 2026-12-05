package com.hms.security;
import org.springframework.boot.context.properties.ConfigurationProperties;
import java.time.Duration;
@ConfigurationProperties(prefix = "app.security") public record SecurityProperties(Jwt jwt, Bootstrap bootstrap, Cors cors, Production production) {
    public record Jwt(String keystorePath, String keystorePassword, String keyAlias, String keyPassword, String issuer, String audience, Duration accessTtl, Duration refreshIdleTtl, Duration refreshAbsoluteTtl, boolean cookieSecure) {}
    public record Bootstrap(boolean enabled, String email, String password) {}
    public record Cors(String allowedOrigins) {}
    public record Production(boolean httpsRequired, String trustedProxyPattern) {}
}
