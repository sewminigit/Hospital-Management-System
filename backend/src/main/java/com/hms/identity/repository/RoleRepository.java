package com.hms.identity.repository;
import com.hms.identity.entity.*; import org.springframework.data.jpa.repository.JpaRepository; import java.util.*;
public interface RoleRepository extends JpaRepository<Role, Short> { Optional<Role> findByName(RoleName name); }
