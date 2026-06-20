package com.example.enterprisedocumentstorageandsharingplatform.controller;

import com.example.enterprisedocumentstorageandsharingplatform.entity.Folder;
import com.example.enterprisedocumentstorageandsharingplatform.entity.FolderPermission;
import com.example.enterprisedocumentstorageandsharingplatform.service.FolderPermissionService;
import com.example.enterprisedocumentstorageandsharingplatform.service.FolderService;
import com.example.enterprisedocumentstorageandsharingplatform.service.OperationLogService;
import com.example.enterprisedocumentstorageandsharingplatform.util.AuthUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/folders")
@RequiredArgsConstructor
public class FolderController {

    private final FolderService folderService;
    private final FolderPermissionService permissionService;
    private final OperationLogService operationLogService;

    // ======================== 原有方法（保持不变） ========================
    @GetMapping
    public ResponseEntity<List<Folder>> children(@RequestParam(required = false) Integer parentFolderId) {
        return ResponseEntity.ok(folderService.getChildren(parentFolderId));
    }

    @GetMapping("/all")
    public ResponseEntity<List<Folder>> all() {
        return ResponseEntity.ok(folderService.getAllFolders());
    }

    @GetMapping("/all/with-personal")
    public ResponseEntity<List<Folder>> allWithPersonal() {
        return ResponseEntity.ok(folderService.getAllFoldersIncludingPersonal());
    }

    @GetMapping("/roots")
    public ResponseEntity<List<Folder>> roots() {
        return ResponseEntity.ok(folderService.getAllRootFolders());
    }

    /**
     * 按部门查根（员工端也可用）
     */
    @GetMapping("/{deptId}/roots")
    public ResponseEntity<List<Folder>> rootsByDepartment(@PathVariable Integer deptId) {
        return ResponseEntity.ok(folderService.getDepartmentRootFolders(deptId));
    }

    @GetMapping("/{parentId}/children")
    public ResponseEntity<List<Folder>> folderChildren(@PathVariable Integer parentId) {
        return ResponseEntity.ok(folderService.getAllSubFolders(parentId));
    }

    @GetMapping("/user/{userId}")
    public ResponseEntity<List<Folder>> userFolders(@PathVariable Integer userId) {
        return ResponseEntity.ok(folderService.getUserFolders(userId));
    }

    @GetMapping("/user/{userId}/children")
    public ResponseEntity<List<Folder>> userFolderChildren(
            @PathVariable Integer userId,
            @RequestParam(required = false) Integer parentFolderId) {
        return ResponseEntity.ok(folderService.getUserFolderChildren(userId, parentFolderId));
    }

    @GetMapping("/user/{userId}/all")
    public ResponseEntity<List<Folder>> userAllFolders(@PathVariable Integer userId) {
        return ResponseEntity.ok(folderService.getAllUserFolders(userId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Folder> get(@PathVariable Integer id) {
        return ResponseEntity.ok(folderService.getFolder(id));
    }

    @PostMapping
    public ResponseEntity<Folder> create(@Valid @RequestBody CreateFolderRequest request,
                                         HttpServletRequest httpRequest) {
        Folder folder = folderService.create(request.getName(), request.getParentFolderId(),
                request.getDepartmentId(), request.getOwnerUserId(), request.getIsPersonal());

        // 创建默认权限
        permissionService.getFolderPermission(folder.getId());

        Integer operatorId = getCurrentUserId(httpRequest);
        operationLogService.logSuccess(operatorId, OperationLogService.TYPE_FOLDER_CREATE,
                "FOLDER", folder.getId(), "创建文件夹: " + folder.getName(), httpRequest);
        return ResponseEntity.status(HttpStatus.CREATED).body(folder);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Folder> rename(@PathVariable Integer id,
                                         @Valid @RequestBody RenameFolderRequest request,
                                         HttpServletRequest httpRequest) {
        Folder folder = folderService.rename(id, request.getName());
        Integer operatorId = getCurrentUserId(httpRequest);
        operationLogService.logSuccess(operatorId, OperationLogService.TYPE_FOLDER_CREATE,
                "FOLDER", id, "重命名文件夹: " + request.getName(), httpRequest);
        return ResponseEntity.ok(folder);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Integer id,
                                       @RequestParam(required = false, defaultValue = "0") Integer deletedBy,
                                       HttpServletRequest httpRequest) {
        Folder folder = folderService.getFolder(id);
        folderService.delete(id, deletedBy);
        operationLogService.logSuccess(deletedBy, OperationLogService.TYPE_FOLDER_DELETE,
                "FOLDER", id, "删除文件夹: " + folder.getName(), httpRequest);
        return ResponseEntity.noContent().build();
    }

    // ======================== 新增：权限管理 ========================
    @GetMapping("/{folderId}/permission")
    @ResponseBody
    public ResponseEntity<FolderPermission> getPermission(@PathVariable Integer folderId) {
        FolderPermission perm = permissionService.getFolderPermission(folderId);
        return ResponseEntity.ok(perm);
    }

    @PutMapping("/{folderId}/permission")
    @ResponseBody
    public ResponseEntity<FolderPermission> updatePermission(@PathVariable Integer folderId,
                                                             @RequestBody Map<String, Boolean> permissions,
                                                             HttpServletRequest request) {
        FolderPermission perm = permissionService.updatePermissions(
                folderId,
                permissions.getOrDefault("canView", true),
                permissions.getOrDefault("canDownload", true),
                permissions.getOrDefault("canUpload", false),
                permissions.getOrDefault("canEdit", false),
                permissions.getOrDefault("canDelete", false)
        );
        return ResponseEntity.ok(perm);
    }

    // ======================== 新增：上传审批 / 水印 标记 ========================

    @PatchMapping("/{folderId}/upload-approval")
    public ResponseEntity<Folder> setUploadApproval(@PathVariable Integer folderId,
                                                     @RequestBody Map<String, Boolean> body) {
        boolean requires = body.getOrDefault("requiresUploadApproval", false);
        Folder updated = folderService.updateUploadApproval(folderId, requires);
        return ResponseEntity.ok(updated);
    }

    @PatchMapping("/{folderId}/watermark")
    public ResponseEntity<Folder> setWatermark(@PathVariable Integer folderId,
                                                @RequestBody Map<String, Object> body) {
        boolean enabled = Boolean.TRUE.equals(body.get("enabled"));
        String text = (String) body.getOrDefault("watermarkText", "");
        Folder updated = folderService.updateWatermark(folderId, enabled, text);
        return ResponseEntity.ok(updated);
    }

    private Integer getCurrentUserId(HttpServletRequest request) {
        if (request == null) return 0;
        Object userId = request.getSession().getAttribute("userId");
        if (userId instanceof Integer) return (Integer) userId;
        if (userId instanceof Long) return ((Long) userId).intValue();
        return 0;
    }

    @Data
    public static class CreateFolderRequest {
        @NotBlank(message = "文件夹名称不能为空")
        private String name;

        private Integer parentFolderId;
        private Integer departmentId;
        private Integer ownerUserId;
        private Boolean isPersonal;
    }

    @Data
    public static class RenameFolderRequest {
        @NotBlank(message = "文件夹名称不能为空")
        private String name;
    }
}