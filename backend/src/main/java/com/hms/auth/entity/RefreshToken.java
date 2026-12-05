package com.hms.auth.entity;
import jakarta.persistence.*; import java.time.Instant; import java.util.UUID;
@Entity @Table(name = "refresh_tokens") public class RefreshToken {
    @Id private UUID id; @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "family_id", nullable = false) private RefreshTokenFamily family; @Column(name = "token_hash", nullable = false, unique = true, length = 64) private String tokenHash; @Column(name = "expires_at", nullable = false) private Instant expiresAt; @Column(name = "used_at") private Instant usedAt; @Column(name = "revoked_at") private Instant revokedAt; @Column(name = "replaced_by_token_id") private UUID replacedByTokenId; @Column(name = "created_at", nullable = false) private Instant createdAt;
    protected RefreshToken() {} public RefreshToken(RefreshTokenFamily family, String hash, Instant expiresAt) { id = UUID.randomUUID(); this.family = family; tokenHash = hash; this.expiresAt = expiresAt; createdAt = Instant.now(); }
    public UUID getId() { return id; } public RefreshTokenFamily getFamily() { return family; } public boolean isUsed() { return usedAt != null; } public boolean isRevoked() { return revokedAt != null; } public boolean isExpired(Instant now) { return now.isAfter(expiresAt); }
    public void markUsed(UUID replacementId) { usedAt = Instant.now(); replacedByTokenId = replacementId; } public void revoke() { if (revokedAt == null) revokedAt = Instant.now(); }
}
