package com.hms.auth.repository;
import com.hms.auth.entity.RefreshTokenFamily; import org.springframework.data.jpa.repository.*; import jakarta.persistence.LockModeType; import org.springframework.data.repository.query.Param; import java.time.Instant; import java.util.*;
public interface RefreshTokenFamilyRepository extends JpaRepository<RefreshTokenFamily, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select f from RefreshTokenFamily f join fetch f.user where f.id = :id") Optional<RefreshTokenFamily> findByIdForUpdate(@Param("id") UUID id);
    @Query("select count(f) > 0 from RefreshTokenFamily f where f.id = :id and f.user.id = :userId and f.revokedAt is null and f.idleExpiresAt > CURRENT_TIMESTAMP and f.absoluteExpiresAt > CURRENT_TIMESTAMP") boolean isActiveForUser(@Param("id") UUID id, @Param("userId") UUID userId);
    @Modifying @Query("update RefreshTokenFamily f set f.revokedAt = :revokedAt, f.revocationReason = 'password change' where f.user.id = :userId and f.revokedAt is null") int revokeActiveForPasswordChange(@Param("userId") UUID userId, @Param("revokedAt") Instant revokedAt);
}
