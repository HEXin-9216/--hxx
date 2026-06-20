package com.example.enterprisedocumentstorageandsharingplatform.service;

import com.example.enterprisedocumentstorageandsharingplatform.entity.FolderPermission;
import com.example.enterprisedocumentstorageandsharingplatform.repository.FolderPermissionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FolderPermissionService {

    private final FolderPermissionRepository permissionRepository;

    @Transactional
    public FolderPermission savePermission(FolderPermission permission) {
        return permissionRepository.save(permission);
    }

    @Transactional(readOnly = true)
    public FolderPermission getFolderPermission(Integer folderId) {
        if (folderId == null || folderId == 0) {
            FolderPermission root = new FolderPermission();
            root.setCanView(true);
            root.setCanDownload(true);
            root.setCanUpload(true);
            root.setCanEdit(true);
            root.setCanDelete(false);
            return root;
        }
        return permissionRepository.findByFolderId(folderId)
                .orElseGet(() -> createDefaultPermission(folderId));
    }

    private FolderPermission createDefaultPermission(Integer folderId) {
        FolderPermission p = new FolderPermission();
        p.setFolderId(folderId);
        p.setCanView(true);
        p.setCanDownload(true);
        p.setCanUpload(true);      // 允许普通员工上传
        p.setCanEdit(true);
        p.setCanDelete(false);
        return permissionRepository.save(p);
    }

    // 权限检查方法（修复版）
    public boolean checkPermission(Integer folderId, String permissionType) {
        FolderPermission perm = getFolderPermission(folderId);
        if (perm == null) return false;

        return switch (permissionType.toLowerCase()) {
            case "upload" -> Boolean.TRUE.equals(perm.getCanUpload());
            case "edit" -> Boolean.TRUE.equals(perm.getCanEdit());
            case "delete" -> Boolean.TRUE.equals(perm.getCanDelete());
            case "download" -> Boolean.TRUE.equals(perm.getCanDownload());
            default -> Boolean.TRUE.equals(perm.getCanView());
        };
    }

    @Transactional
    public FolderPermission updatePermissions(Integer folderId, Boolean canView, Boolean canDownload,
                                              Boolean canUpload, Boolean canEdit, Boolean canDelete) {
        FolderPermission perm = getFolderPermission(folderId);
        if (canView != null) perm.setCanView(canView);
        if (canDownload != null) perm.setCanDownload(canDownload);
        if (canUpload != null) perm.setCanUpload(canUpload);
        if (canEdit != null) perm.setCanEdit(canEdit);
        if (canDelete != null) perm.setCanDelete(canDelete);
        return permissionRepository.save(perm);
    }
}