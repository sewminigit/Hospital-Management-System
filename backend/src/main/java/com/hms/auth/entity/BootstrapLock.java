package com.hms.auth.entity;
import jakarta.persistence.*;
@Entity @Table(name = "bootstrap_locks") public class BootstrapLock { @Id private String name; protected BootstrapLock() {} public String getName() { return name; } }
