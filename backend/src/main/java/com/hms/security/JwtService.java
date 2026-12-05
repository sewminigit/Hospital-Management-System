package com.hms.security;
import com.hms.identity.entity.User; import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm; import org.springframework.security.oauth2.jwt.*; import org.springframework.stereotype.Service; import java.time.*; import java.util.*;
@Service public class JwtService {
    private final JwtEncoder encoder; private final SecurityProperties properties; private final Clock clock = Clock.systemUTC();
    public JwtService(JwtEncoder encoder, SecurityProperties properties) { this.encoder = encoder; this.properties = properties; }
    public String issue(User user, UUID familyId) { Instant now = clock.instant(); var roles = user.getRoles().stream().map(role -> role.getName().name()).sorted().toList(); JwtClaimsSet claims = JwtClaimsSet.builder().issuer(properties.jwt().issuer()).audience(List.of(properties.jwt().audience())).subject(user.getId().toString()).issuedAt(now).expiresAt(now.plus(properties.jwt().accessTtl())).id(UUID.randomUUID().toString()).claim("sid", familyId.toString()).claim("av", user.getAuthVersion()).claim("roles", roles).build(); return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).type("JWT").build(), claims)).getTokenValue(); }
    public long accessExpiresInSeconds() { return properties.jwt().accessTtl().toSeconds(); }
}
