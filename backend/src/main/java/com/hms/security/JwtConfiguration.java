package com.hms.security;
import com.nimbusds.jose.jwk.*; import com.nimbusds.jose.jwk.source.ImmutableJWKSet; import org.springframework.context.annotation.*; import org.springframework.security.oauth2.core.*; import org.springframework.security.oauth2.jwt.*; import java.io.*; import java.nio.file.*; import java.security.*; import java.security.interfaces.RSAPrivateKey; import java.security.interfaces.RSAPublicKey; import java.time.Duration;
@Configuration public class JwtConfiguration {
    @Bean JwtEncoder jwtEncoder(SecurityProperties properties) throws Exception { RSAKey key = rsaKey(properties); return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key))); }
    @Bean JwtDecoder jwtDecoder(SecurityProperties properties) throws Exception { var decoder = NimbusJwtDecoder.withPublicKey(rsaKey(properties).toRSAPublicKey()).build(); var issuer = JwtValidators.createDefaultWithIssuer(properties.jwt().issuer()); var timestamps = new JwtTimestampValidator(Duration.ZERO); OAuth2TokenValidator<Jwt> audience = token -> token.getAudience().contains(properties.jwt().audience()) ? OAuth2TokenValidatorResult.success() : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token")); decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(issuer, timestamps, audience)); return decoder; }
    private RSAKey rsaKey(SecurityProperties properties) throws Exception {
        var jwt = properties.jwt(); KeyStore store = KeyStore.getInstance("PKCS12");
        try (InputStream input = Files.newInputStream(Path.of(jwt.keystorePath()))) { store.load(input, jwt.keystorePassword().toCharArray()); }
        PrivateKey privateKey = (PrivateKey) store.getKey(jwt.keyAlias(), jwt.keyPassword().toCharArray());
        RSAPublicKey publicKey = (RSAPublicKey) store.getCertificate(jwt.keyAlias()).getPublicKey();
        return new RSAKey.Builder(publicKey).privateKey((RSAPrivateKey) privateKey).keyID(jwt.keyAlias()).build();
    }
}
