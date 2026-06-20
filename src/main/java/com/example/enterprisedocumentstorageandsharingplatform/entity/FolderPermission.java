package com.example.enterprisedocumentstorageandsharingplatform.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "folder_permission")
public class FolderPermission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "folder_id", nullable = false, unique = true)
    private Integer folderId;

    // 本部门普通员工的权限（超级管理员和部门管理员默认拥有全部权限）
    @Column(name = "can_view")
    private Boolean canView = true;

    @Column(name = "can_download")
    private Boolean canDownload = true;

    @Column(name = "can_upload")
    private Boolean canUpload = false;

    @Column(name = "can_edit")
    private Boolean canEdit = false;

    @Column(name = "can_delete")
    private Boolean canDelete = false;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
        if (canView == null) canView = true;
        if (canDownload == null) canDownload = true;
        if (canUpload == null) canUpload = false;
        if (canEdit == null) canEdit = false;
        if (canDelete == null) canDelete = false;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    // 工具方法：是否拥有某权限
    public boolean hasPermission(String permissionType) {
        if (permissionType == null) return false;
        return switch (permissionType.toLowerCase()) {
            case "view", "preview" -> Boolean.TRUE.equals(canView);
            case "download" -> Boolean.TRUE.equals(canDownload);
            case "upload" -> Boolean.TRUE.equals(canUpload);
            case "edit", "rename" -> Boolean.TRUE.equals(canEdit);
            case "delete" -> Boolean.TRUE.equals(canDelete);
            default -> false;
        };
    }
}