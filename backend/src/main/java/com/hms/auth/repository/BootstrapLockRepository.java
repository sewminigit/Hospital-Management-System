package com.hms.auth.repository;
import com.hms.auth.entity.BootstrapLock; import org.springframework.data.jpa.repository.*; import jakarta.persistence.LockModeType; import org.springframework.data.repository.query.Param; import java.util.*;
public interface BootstrapLockRepository extends JpaRepository<BootstrapLock, String> { @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select b from BootstrapLock b where b.name = :name") Optional<BootstrapLock> lockByName(@Param("name") String name); }
