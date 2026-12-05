package com.hms.identity.entity;
import jakarta.persistence.*;
@Entity @Table(name = "roles") public class Role {
    @Id private Short id;
    @Enumerated(EnumType.STRING) @Column(nullable = false, unique = true) private RoleName name;
    protected Role() {} public Role(Short id, RoleName name) { this.id = id; this.name = name; }
    public Short getId() { return id; } public RoleName getName() { return name; }
}
