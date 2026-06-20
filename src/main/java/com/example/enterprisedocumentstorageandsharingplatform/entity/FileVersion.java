package com.example.enterprisedocumentstorageandsharingplatform.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "file_version")
public class FileVersion {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    
    @Column(name = "file_id", nullable = false)
    private Integer fileId;
    
    @Column(name = "version_number", nullable = false)
    private Integer versionNumber;
    
    @Column(name = "storage_path", length = 500)
    private String storagePath;
    
    @Column(name = "file_size")
    private Long fileSize;
    
    @Column(name = "uploaded_by")
    private Integer uploadedBy;
    
    @Column(name = "upload_time")
    private LocalDateTime uploadTime;
    
    @Column(name = "is_current")
    private Boolean isCurrent = false;

    @Column(name = "change_desc", length = 500)
    private String changeDesc;

    @PrePersist
    protected void onCreate() {
        uploadTime = LocalDateTime.now();
        if (isCurrent == null) isCurrent = false;
    }
}
