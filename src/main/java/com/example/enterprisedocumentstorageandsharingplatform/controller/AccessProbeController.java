package com.example.enterprisedocumentstorageandsharingplatform.controller;

import com.example.enterprisedocumentstorageandsharingplatform.entity.File;
import com.example.enterprisedocumentstorageandsharingplatform.entity.Folder;
import com.example.enterprisedocumentstorageandsharingplatform.repository.FileRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.FolderRepository;
import com.example.enterprisedocumentstorageandsharingplatform.service.FileAccessService;
import com.example.enterprisedocumentstorageandsharingplatform.service.FolderAccessService;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/**
 * 权限探测：前端按钮灰显用
 *
 * GET /api/files/{id}/access                文件级探测
 * GET /api/folders/{id}/access              文件夹级探测
 * GET /api/files/access?folderId={id}       通过 folderId 反查（前端文件树用）
 */
@RestController
@RequiredArgsConstructor
public class AccessProbeController {

    private final FileAccessService fileAccessService;
    private final FolderAccessService folderAccessService;
    private final FileRepository fileRepository;
    private final FolderRepository folderRepository;

    @GetMapping("/api/files/{id}/access")
    public ResponseEntity<?> probeFile(@PathVariable Integer id, HttpSession session) {
        Integer userId = (Integer) session.getAttribute("userId");
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("error", "请先登录"));
        }
        FileAccessService.FilePermissionView v = fileAccessService.getEffective(userId, id);
        return toResult(userId, id, "fileId", v.canView, v.canDownload, v.canUpload, v.canEdit, v.canDelete);
    }

    @GetMapping("/api/folders/{id}/access")
    public ResponseEntity<?> probeFolder(@PathVariable Integer id, HttpSession session) {
        Integer userId = (Integer) session.getAttribute("userId");
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("error", "请先登录"));
        }
        FolderAccessService.FolderPermissionView v = folderAccessService.getEffective(userId, id);
        return toResult(userId, id, "folderId", v.canView, v.canDownload, v.canUpload, v.canEdit, v.canDelete);
    }

    /**
     * 供前端文件树用：通过 folderId 直接探测（不通过文件）
     */
    @GetMapping("/api/files/access")
    public ResponseEntity<?> probeByFolder(@RequestParam Integer folderId, HttpSession session) {
        Integer userId = (Integer) session.getAttribute("userId");
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("error", "请先登录"));
        }
        FolderAccessService.FolderPermissionView v = folderAccessService.getEffective(userId, folderId);
        return toResult(userId, folderId, "folderId", v.canView, v.canDownload, v.canUpload, v.canEdit, v.canDelete);
    }

    private ResponseEntity<?> toResult(Integer userId, Integer id, String idKey,
                                       boolean canView, boolean canDownload, boolean canUpload,
                                       boolean canEdit, boolean canDelete) {
        Map<String, Object> result = new HashMap<>();
        result.put("userId", userId);
        result.put(idKey, id);
        result.put("canView", canView);
        result.put("canDownload", canDownload);
        result.put("canUpload", canUpload);
        result.put("canEdit", canEdit);
        result.put("canDelete", canDelete);
        return ResponseEntity.ok(result);
    }
}
