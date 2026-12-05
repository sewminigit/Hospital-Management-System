package com.hms.staff.entity;
import jakarta.persistence.*; import java.time.Instant; import java.util.UUID;
@Entity @Table(name = "departments") public class Department {
 @Id private UUID id; @Column(nullable=false,length=20) private String code; @Column(nullable=false,length=100) private String name; @Column(nullable=false) private boolean active=true; @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt; @Column(name="updated_at",nullable=false) private Instant updatedAt;
 protected Department() {} public Department(String code,String name){id=UUID.randomUUID();this.code=code;this.name=name;createdAt=Instant.now();updatedAt=createdAt;} @PreUpdate void touch(){updatedAt=Instant.now();} public UUID getId(){return id;} public String getCode(){return code;} public String getName(){return name;} public boolean isActive(){return active;} public void update(String code,String name,boolean active){this.code=code;this.name=name;this.active=active;}
}
