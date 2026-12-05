package com.hms.identity.repository;
import com.hms.identity.entity.*; import org.springframework.data.jpa.repository.JpaRepository; import java.util.*;
public interface UserRepository extends JpaRepository<User, UUID> { Optional<User> findByEmailIgnoreCase(String email); boolean existsByRoles_Name(RoleName name); long countByEnabledTrueAndRoles_Name(RoleName name); }
