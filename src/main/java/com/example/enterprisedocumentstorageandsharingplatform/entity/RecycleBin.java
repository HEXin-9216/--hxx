package com.example.enterprisedocumentstorageandsharingplatform.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "recycle_bin")
public class RecycleBin {
    
    public enum ResourceType {
        file, folder
    }
    
    public enum RestoreScope {
        global, personal
    }
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    
    @Enumerated(EnumType.STRING)
    @Column(name = "resource_type")
    private ResourceType resourceType;
    
    @Column(name = "resource_id", nullable = false)
    private Integer resourceId;
    
    @Column(name = "original_path", length = 1000)
    private String originalPath;
    
    @Column(name = "deleted_by", nullable = false)
    private Integer deletedBy;
    
    @Column(name = "deleted_time")
    private LocalDateTime deletedTime;
    
    @Enumerated(EnumType.STRING)
    @Column(name = "restore_scope")
    private RestoreScope restoreScope;
    
    @PrePersist
    protected void onCreate() {
        deletedTime = LocalDateTime.now();
    }
}
