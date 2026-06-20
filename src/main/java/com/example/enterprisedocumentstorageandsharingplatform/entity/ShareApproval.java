package com.example.enterprisedocumentstorageandsharingplatform.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "share_approval")
public class ShareApproval {

    public enum ResourceType {
        file, folder
    }

    public enum TargetType {
        department, user, all
    }

    public enum Status {
        pending, approved, rejected
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "requester_id", nullable = false)
    private Integer requesterId;

    @Enumerated(EnumType.STRING)
    @Column(name = "resource_type")
    private ResourceType resourceType;

    @Column(name = "resource_id")
    private Integer resourceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type")
    private TargetType targetType;

    @Column(name = "target_id")
    private Integer targetId;

    @Column(name = "remark", columnDefinition = "TEXT")
    private String remark;

    @Column(name = "share_password")
    private String sharePassword;

    @Column(name = "expire_time")
    private LocalDateTime expireTime;

    @Enumerated(EnumType.STRING)
    @Column(name = "status")
    private Status status = Status.pending;

    @Column(name = "approver_id")
    private Integer approverId;

    @Column(name = "approval_remark", columnDefinition = "TEXT")
    private String approvalRemark;

    @Column(name = "applied_at")
    private LocalDateTime appliedAt;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    @Column(name = "generated_share_id")
    private Integer generatedShareId;

    @PrePersist
    protected void onCreate() {
        appliedAt = LocalDateTime.now();
        if (status == null) status = Status.pending;
    }
}
