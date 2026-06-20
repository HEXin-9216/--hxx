package com.example.enterprisedocumentstorageandsharingplatform.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "folder")
public class Folder {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    
    @Column(name = "name", nullable = false, length = 255)
    private String name;
    
    @Column(name = "parent_folder_id")
    private Integer parentFolderId;
    
    @Column(name = "department_id")
    private Integer departmentId;
    
    @Column(name = "owner_user_id")
    private Integer ownerUserId;
    
    @Column(name = "is_personal")
    private Boolean isPersonal = false;

    @Column(name = "requires_upload_approval")
    private Boolean requiresUploadApproval = false;

    @Column(name = "watermark_enabled")
    private Boolean watermarkEnabled = false;

    @Column(name = "watermark_text", length = 255)
    private String watermarkText;
    
    @Column(name = "created_at")
    private LocalDateTime createdAt;
    
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
    
    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
        if (isPersonal == null) isPersonal = false;
        if (requiresUploadApproval == null) requiresUploadApproval = false;
        if (watermarkEnabled == null) watermarkEnabled = false;
    }
    
    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
