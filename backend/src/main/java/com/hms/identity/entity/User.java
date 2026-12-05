package com.hms.identity.entity;
import jakarta.persistence.*;
import java.time.Instant; import java.util.*;
@Entity @Table(name = "users") public class User {
    @Id private UUID id;
    @Column(nullable = false, length = 254) private String email;
    @Column(name = "password_hash", nullable = false, length = 100) private String passwordHash;
    @Column(nullable = false) private boolean enabled = true;
    @Column(name = "auth_version", nullable = false) private int authVersion;
    @Column(name = "must_change_password", nullable = false) private boolean mustChangePassword;
    @Column(name = "last_login_at") private Instant lastLoginAt;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    @ManyToMany(fetch = FetchType.EAGER) @JoinTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"), inverseJoinColumns = @JoinColumn(name = "role_id")) private Set<Role> roles = new HashSet<>();
    protected User() {}
    public User(String email, String passwordHash, Set<Role> roles) { id = UUID.randomUUID(); this.email = email; this.passwordHash = passwordHash; this.roles = new HashSet<>(roles); createdAt = Instant.now(); updatedAt = createdAt; }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }
    public UUID getId() { return id; } public String getEmail() { return email; } public String getPasswordHash() { return passwordHash; } public boolean isEnabled() { return enabled; } public boolean isMustChangePassword() { return mustChangePassword; } public int getAuthVersion() { return authVersion; } public Set<Role> getRoles() { return Set.copyOf(roles); }
    public void recordLogin() { lastLoginAt = Instant.now(); }
    public void changePasswordHash(String replacementHash) { passwordHash = replacementHash; authVersion++; }
    public void resetPasswordHash(String replacementHash) { passwordHash = replacementHash; mustChangePassword = true; authVersion++; }
    public void completePasswordChange(String replacementHash) { passwordHash = replacementHash; mustChangePassword = false; authVersion++; }
    public void setEnabled(boolean replacement) { enabled = replacement; authVersion++; }
    public void assignRoles(Set<Role> replacement) { roles = new HashSet<>(replacement); authVersion++; }
}
