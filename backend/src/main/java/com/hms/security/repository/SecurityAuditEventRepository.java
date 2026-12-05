package com.hms.security.repository;
import com.hms.security.entity.SecurityAuditEvent; import org.springframework.data.jpa.repository.*; import java.util.UUID;
public interface SecurityAuditEventRepository extends JpaRepository<SecurityAuditEvent, UUID>,JpaSpecificationExecutor<SecurityAuditEvent> {}
