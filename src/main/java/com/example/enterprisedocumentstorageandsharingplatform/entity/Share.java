package com.example.enterprisedocumentstorageandsharingplatform.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "share")
public class Share {

    public enum ResourceType {
        file, folder
    }

    // 分享目标类型
    public enum TargetType {
        department,  // 分享给部门
        user,        // 分享给指定用户
        all          // 所有人可访问
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Enumerated(EnumType.STRING)
    @Column(name = "resource_type")
    private ResourceType resourceType;

    @Column(name = "resource_id")
    private Integer resourceId;

    @Column(name = "created_by", nullable = false)
    private Integer createdBy;

    @Column(name = "share_token", unique = true, nullable = false, length = 64)
    private String shareToken;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type")
    private TargetType targetType = TargetType.all;  // 默认是所有人可访问

    @Column(name = "target_id")
    private Integer targetId;  // 部门ID或用户ID，根据targetType而定

    @Column(name = "expire_time")
    private LocalDateTime expireTime;

    @Column(name = "share_password", length = 255)
    private String sharePassword;

    @Column(name = "remark", columnDefinition = "TEXT")
    private String remark;

    @Column(name = "is_active")
    private Boolean isActive = true;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        if (isActive == null) isActive = true;
        if (targetType == null) targetType = TargetType.all;
    }
}
