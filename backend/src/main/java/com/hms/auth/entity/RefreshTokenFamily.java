package com.hms.auth.entity;
import com.hms.identity.entity.User; import jakarta.persistence.*; import java.time.Instant; import java.util.UUID;
@Entity @Table(name = "refresh_token_families") public class RefreshTokenFamily {
    @Id private UUID id; @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "user_id", nullable = false) private User user;
    @Column(name = "idle_expires_at", nullable = false) private Instant idleExpiresAt; @Column(name = "absolute_expires_at", nullable = false) private Instant absoluteExpiresAt; @Column(name = "revoked_at") private Instant revokedAt; @Column(name = "revocation_reason") private String revocationReason; @Column(name = "created_at", nullable = false) private Instant createdAt;
    protected RefreshTokenFamily() {} public RefreshTokenFamily(User user, Instant idle, Instant absolute) { id = UUID.randomUUID(); this.user = user; idleExpiresAt = idle; absoluteExpiresAt = absolute; createdAt = Instant.now(); }
    public UUID getId() { return id; } public User getUser() { return user; } public Instant getIdleExpiresAt() { return idleExpiresAt; } public Instant getAbsoluteExpiresAt() { return absoluteExpiresAt; } public boolean isRevoked() { return revokedAt != null; } public boolean isExpired(Instant now) { return now.isAfter(idleExpiresAt) || now.isAfter(absoluteExpiresAt); }
    public void rotateIdleExpiry(Instant candidate) { idleExpiresAt = candidate.isAfter(absoluteExpiresAt) ? absoluteExpiresAt : candidate; } public void revoke(String reason) { if (revokedAt == null) { revokedAt = Instant.now(); revocationReason = reason; } }
}
