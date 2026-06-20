package com.example.enterprisedocumentstorageandsharingplatform.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "file")
public class File {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    
    @Column(name = "name", nullable = false, length = 255)
    private String name;
    
    @Column(name = "folder_id", nullable = false)
    private Integer folderId;
    
    @Column(name = "upload_user_id")
    private Integer uploadUserId;
    
    @Column(name = "file_size")
    private Long fileSize;
    
    @Column(name = "storage_path", length = 500)
    private String storagePath;
    
    @Column(name = "mime_type", length = 100)
    private String mimeType;
    
    @Column(name = "current_version_id")
    private Integer currentVersionId;
    
    @Column(name = "watermark_enabled")
    private Boolean watermarkEnabled = false;
    
    @Column(name = "is_deleted")
    private Boolean isDeleted = false;
    
    @Column(name = "created_at")
    private LocalDateTime createdAt;
    
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
    
    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
        if (watermarkEnabled == null) watermarkEnabled = false;
        if (isDeleted == null) isDeleted = false;
    }
    
    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
