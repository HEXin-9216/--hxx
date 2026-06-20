package com.example.enterprisedocumentstorageandsharingplatform.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "operation_log", indexes = {
    @Index(name = "idx_user_time", columnList = "user_id, created_at"),
    @Index(name = "idx_type_time", columnList = "operation_type, created_at")
})
public class OperationLog {

    private static final String C_LOGIN  = "LOGIN";
    private static final String C_FILE   = "FILE";
    private static final String C_PERM   = "PERMISSION";

    private static final String T_LOGIN          = "LOGIN";
    private static final String T_LOGOUT         = "LOGOUT";
    private static final String T_LOGIN_FAILED   = "LOGIN_FAILED";
    private static final String T_LOGIN_LOCKED   = "LOGIN_LOCKED";
    private static final String T_PERM_CHANGE    = "PERMISSION_CHANGE";
    private static final String T_USER_CREATE    = "USER_CREATE";
    private static final String T_USER_UPDATE    = "USER_UPDATE";
    private static final String T_USER_DELETE    = "USER_DELETE";
    private static final String T_USER_UNLOCK    = "USER_UNLOCK";
    private static final String T_PWD_CHANGE     = "PASSWORD_CHANGE";
    private static final String T_DEPT_CREATE    = "DEPT_CREATE";
    private static final String T_DEPT_UPDATE    = "DEPT_UPDATE";
    private static final String T_DEPT_DELETE    = "DEPT_DELETE";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private Integer userId;

    @Column(name = "operation_type", length = 50)
    private String operationType;

    @Column(name = "target_type", length = 50)
    private String targetType;

    @Column(name = "target_id")
    private Integer targetId;

    @Column(name = "detail", columnDefinition = "TEXT")
    private String detail;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    @Column(name = "user_agent", columnDefinition = "TEXT")
    private String userAgent;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "result", length = 20)
    private String result; // SUCCESS / FAILURE

    @Column(name = "log_category", length = 50)
    private String logCategory;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        if (result == null) result = "SUCCESS";
        if (logCategory == null) logCategory = inferCategory(operationType);
    }

    private String inferCategory(String type) {
        if (type == null) return C_FILE;
        return switch (type) {
            case T_LOGIN, T_LOGOUT, T_LOGIN_FAILED, T_LOGIN_LOCKED -> C_LOGIN;
            case T_PERM_CHANGE, T_USER_CREATE, T_USER_UPDATE, T_USER_DELETE,
                 T_USER_UNLOCK, T_PWD_CHANGE, T_DEPT_CREATE, T_DEPT_UPDATE, T_DEPT_DELETE -> C_PERM;
            default -> C_FILE;
        };
    }
}
