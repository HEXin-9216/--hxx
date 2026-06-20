package com.example.enterprisedocumentstorageandsharingplatform.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "\"user\"")
public class User {
    
    public enum Role {
        super_admin, dept_admin, employee
    }
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    
    @Column(name = "username", unique = true, nullable = false, length = 50)
    private String username;
    
    @Column(name = "password", nullable = false, length = 500)
    private String password;
    
    @Column(name = "real_name", length = 50)
    private String realName;
    
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false)
    private Role role;
    
    @Column(name = "department_id")
    private Integer departmentId;
    
    @Column(name = "personal_root_folder_id")
    private Integer personalRootFolderId;
    
    @Column(name = "login_fail_count")
    private Integer loginFailCount = 0;
    
    @Column(name = "is_locked")
    private Boolean isLocked = false;
    
    @Column(name = "lock_time")
    private LocalDateTime lockTime;
    
    @Column(name = "last_login_ip", length = 45)
    private String lastLoginIp;
    
    @Column(name = "last_login_time")
    private LocalDateTime lastLoginTime;
    
    @Column(name = "created_at")
    private LocalDateTime createdAt;
    
    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        if (loginFailCount == null) loginFailCount = 0;
        if (isLocked == null) isLocked = false;
    }
}
