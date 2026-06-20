package com.example.enterprisedocumentstorageandsharingplatform.controller;

import com.example.enterprisedocumentstorageandsharingplatform.entity.File;
import com.example.enterprisedocumentstorageandsharingplatform.entity.Folder;
import com.example.enterprisedocumentstorageandsharingplatform.entity.RecycleBin;
import com.example.enterprisedocumentstorageandsharingplatform.entity.Share;
import com.example.enterprisedocumentstorageandsharingplatform.entity.User;
import com.example.enterprisedocumentstorageandsharingplatform.repository.FileRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.FolderRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.RecycleBinRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.ShareRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.UserRepository;
import com.example.enterprisedocumentstorageandsharingplatform.service.FileService;
import com.example.enterprisedocumentstorageandsharingplatform.service.FolderService;
import com.example.enterprisedocumentstorageandsharingplatform.service.RecycleBinService;
import java.io.IOException;
import java.util.Objects;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 员工个人中心 API
 *
 * 负责：
 * 1. 个人根文件夹的自动创建/获取
 * 2. 个人文件的上传、查看、重命名、删除
 * 3. 个人文件夹的创建、重命名、删除
 * 4. 个人回收站（只显示该员工自己删除的条目）
 */
@RestController
@RequestMapping("/api/employees")
@RequiredArgsConstructor
public class EmployeePersonalController {

    private final FolderService folderService;
    private final FolderRepository folderRepository;
    private final FileService fileService;
    private final FileRepository fileRepository;
    private final RecycleBinService recycleBinService;
    private final RecycleBinRepository recycleBinRepository;
    private final ShareRepository shareRepository;
    private final UserRepository userRepository;

    // ======================== 个人根文件夹 ========================

    /**
     * 获取或自动创建当前员工的个人根文件夹
     * POST /api/employees/personal-folder/init
     */
    @PostMapping("/personal-folder/init")
    @Transactional
    public ResponseEntity<?> initPersonalFolder(HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        User user = userRepository.findById(userId).orElse(null);
        if (user == null) return ResponseEntity.status(404).body(Map.of("error", "用户不存在"));

        Folder root = null;
        if (user.getPersonalRootFolderId() != null) {
            root = folderRepository.findById(user.getPersonalRootFolderId()).orElse(null);
        }
        if (root == null) {
            root = folderService.create(
                    user.getRealName() != null ? user.getRealName() + " 的文件" : user.getUsername() + " 的文件",
                    null,
                    user.getDepartmentId(),
                    userId,
                    true
            );
            user.setPersonalRootFolderId(root.getId());
            userRepository.save(user);
        }
        return ResponseEntity.ok(toFolderMap(root));
    }

    /**
     * 个人文件上传：固定上传到个人根文件夹，避免前端 folderId 或文件夹状态导致失败
     * POST /api/employees/personal-folder/upload
     */
    @PostMapping(value = "/personal-folder/upload", consumes = "multipart/form-data")
    @Transactional
    public ResponseEntity<?> uploadPersonalFile(
            @RequestParam("file") MultipartFile multipart,
            @RequestParam(value = "folderId", required = false) Integer folderId,
            HttpSession session) throws IOException {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        User user = userRepository.findById(userId).orElse(null);
        if (user == null) return ResponseEntity.status(404).body(Map.of("error", "用户不存在"));

        Folder root = null;
        if (user.getPersonalRootFolderId() != null) {
            root = folderRepository.findById(user.getPersonalRootFolderId()).orElse(null);
        }
        if (root == null) {
            root = folderService.create(
                    user.getRealName() != null ? user.getRealName() + " 的文件" : user.getUsername() + " 的文件",
                    null,
                    user.getDepartmentId(),
                    userId,
                    true
            );
            user.setPersonalRootFolderId(root.getId());
            userRepository.save(user);
        }

        Integer targetFolderId = folderId != null && folderId > 0 ? folderId : root.getId();
        FileService.UploadResult result = fileService.upload(multipart, targetFolderId, userId);
        return ResponseEntity.ok(result);
    }

    /**
     * 获取当前员工的个人根文件夹
     * GET /api/employees/personal-folder
     */
    @GetMapping("/personal-folder")
    public ResponseEntity<?> getPersonalFolder(HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        User user = userRepository.findById(userId).orElse(null);
        if (user == null) return ResponseEntity.status(404).body(Map.of("error", "用户不存在"));

        if (user.getPersonalRootFolderId() == null) {
            return ResponseEntity.ok(Map.of("exists", false, "message", "尚未初始化个人文件夹"));
        }

        Folder root = folderRepository.findById(user.getPersonalRootFolderId()).orElse(null);
        if (root == null) return ResponseEntity.ok(Map.of("exists", false));

        return ResponseEntity.ok(Map.of("exists", true, "folder", toFolderMap(root)));
    }

    // ======================== 个人文件夹 CRUD ========================

    /**
     * 获取个人文件夹下的子文件夹
     * GET /api/employees/personal-folder/{folderId}/children
     */
    @GetMapping("/personal-folder/{folderId}/children")
    public ResponseEntity<?> getPersonalChildren(@PathVariable Integer folderId, HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        Folder folder = folderRepository.findById(folderId).orElse(null);
        if (folder == null) return ResponseEntity.status(404).body(Map.of("error", "文件夹不存在"));
        if (!Objects.equals(userId,folder.getOwnerUserId())) return ResponseEntity.status(403).body(Map.of("error", "无权访问"));

        List<Folder> children = folderService.getUserFolderChildren(userId, folderId);
        List<Map<String, Object>> result = children.stream().map(this::toFolderMap).collect(Collectors.toList());
        return ResponseEntity.ok(result);
    }

    /**
     * 创建个人子文件夹
     * POST /api/employees/personal-folder/{parentFolderId}/folders
     */
    @PostMapping("/personal-folder/{parentFolderId}/folders")
    public ResponseEntity<?> createPersonalSubFolder(
            @PathVariable Integer parentFolderId,
            @RequestBody Map<String, String> body,
            HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        Folder parent = folderRepository.findById(parentFolderId).orElse(null);
        if (parent == null) return ResponseEntity.status(404).body(Map.of("error", "父文件夹不存在"));
        if (!Objects.equals(userId,parent.getOwnerUserId())) return ResponseEntity.status(403).body(Map.of("error", "无权操作"));

        String name = body.get("name");
        if (name == null || name.isBlank()) return ResponseEntity.badRequest().body(Map.of("error", "文件夹名称不能为空"));

        User user = userRepository.findById(userId).orElse(null);
        Folder created = folderService.create(name, parentFolderId, user.getDepartmentId(), userId, true);
        return ResponseEntity.ok(toFolderMap(created));
    }

    /**
     * 重命名个人文件夹
     * PUT /api/employees/personal-folder/folders/{folderId}
     */
    @PutMapping("/personal-folder/folders/{folderId}")
    public ResponseEntity<?> renamePersonalFolder(
            @PathVariable Integer folderId,
            @RequestBody Map<String, String> body,
            HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        Folder folder = folderRepository.findById(folderId).orElse(null);
        if (folder == null) return ResponseEntity.status(404).body(Map.of("error", "文件夹不存在"));
        if (!Objects.equals(userId,folder.getOwnerUserId())) return ResponseEntity.status(403).body(Map.of("error", "无权操作"));

        String name = body.get("name");
        if (name == null || name.isBlank()) return ResponseEntity.badRequest().body(Map.of("error", "文件夹名称不能为空"));

        Folder updated = folderService.rename(folderId, name);
        return ResponseEntity.ok(toFolderMap(updated));
    }

    /**
     * 删除个人文件夹（含内容）
     * DELETE /api/employees/personal-folder/folders/{folderId}
     */
    @DeleteMapping("/personal-folder/folders/{folderId}")
    public ResponseEntity<?> deletePersonalFolder(@PathVariable Integer folderId, HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        Folder folder = folderRepository.findById(folderId).orElse(null);
        if (folder == null) return ResponseEntity.status(404).body(Map.of("error", "文件夹不存在"));
        if (!Objects.equals(userId,folder.getOwnerUserId())) return ResponseEntity.status(403).body(Map.of("error", "无权操作"));

        folderService.delete(folderId, userId);
        return ResponseEntity.ok(Map.of("message", "删除成功"));
    }

    // ======================== 个人文件操作 ========================

    /**
     * 获取个人文件夹下的文件
     * GET /api/employees/personal-folder/{folderId}/files
     */
    @GetMapping("/personal-folder/{folderId}/files")
    public ResponseEntity<?> getPersonalFiles(@PathVariable Integer folderId, HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        Folder folder = folderRepository.findById(folderId).orElse(null);
        if (folder != null && !Objects.equals(userId,folder.getOwnerUserId())) {
            return ResponseEntity.status(403).body(Map.of("error", "无权访问"));
        }

        List<File> files = fileRepository.findByFolderIdAndIsDeletedFalse(folderId);
        List<Map<String, Object>> result = files.stream().map(this::toFileMap).collect(Collectors.toList());
        return ResponseEntity.ok(result);
    }

    /**
     * 重命名个人文件
     * PUT /api/employees/personal-folder/files/{fileId}/rename
     */
    @PutMapping("/personal-folder/files/{fileId}/rename")
    public ResponseEntity<?> renamePersonalFile(
            @PathVariable Integer fileId,
            @RequestBody Map<String, String> body,
            HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        File file = fileRepository.findById(fileId).orElse(null);
        if (file == null) return ResponseEntity.status(404).body(Map.of("error", "文件不存在"));
        if (!Objects.equals(userId,file.getUploadUserId())) return ResponseEntity.status(403).body(Map.of("error", "无权操作"));

        String name = body.get("name");
        if (name == null || name.isBlank()) return ResponseEntity.badRequest().body(Map.of("error", "文件名不能为空"));

        File updated = fileService.rename(fileId, name);
        return ResponseEntity.ok(toFileMap(updated));
    }

    /**
     * 删除个人文件（进个人回收站）
     * DELETE /api/employees/personal-folder/files/{fileId}
     */
    @DeleteMapping("/personal-folder/files/{fileId}")
    public ResponseEntity<?> deletePersonalFile(@PathVariable Integer fileId, HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        File file = fileRepository.findById(fileId).orElse(null);
        if (file == null) return ResponseEntity.status(404).body(Map.of("error", "文件不存在"));
        if (!Objects.equals(userId,file.getUploadUserId())) return ResponseEntity.status(403).body(Map.of("error", "无权操作"));

        fileService.delete(fileId, userId);
        return ResponseEntity.ok(Map.of("message", "删除成功"));
    }

    // ======================== 个人回收站 ========================

    /**
     * 获取当前员工的个人回收站
     * GET /api/employees/recycle-bin
     */
    @GetMapping("/recycle-bin")
    public ResponseEntity<?> getPersonalRecycleBin(HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        List<RecycleBin> records = recycleBinRepository.findByDeletedBy(userId);
        List<Map<String, Object>> result = records.stream().map(this::toRecycleBinMap).collect(Collectors.toList());
        return ResponseEntity.ok(result);
    }

    /**
     * 恢复个人回收站条目
     * POST /api/employees/recycle-bin/{id}/restore
     */
    @PostMapping("/recycle-bin/{id}/restore")
    public ResponseEntity<?> restorePersonalItem(@PathVariable Integer id, HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        recycleBinService.restore(id);
        return ResponseEntity.ok(Map.of("message", "已恢复"));
    }

    /**
     * 彻底删除个人回收站条目
     * DELETE /api/employees/recycle-bin/{id}
     */
    @DeleteMapping("/recycle-bin/{id}")
    public ResponseEntity<?> permanentlyDeletePersonalItem(@PathVariable Integer id, HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        recycleBinService.permanentlyDelete(id);
        return ResponseEntity.ok(Map.of("message", "已彻底删除"));
    }

    // ======================== 辅助方法 ========================

    private Integer getSessionUserId(HttpSession session) {
        Object userId = session.getAttribute("userId");
        if (userId instanceof Integer) return (Integer) userId;
        if (userId instanceof Long) return ((Long) userId).intValue();
        return null;
    }

    private Map<String, Object> toFolderMap(Folder f) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", f.getId());
        m.put("name", f.getName());
        m.put("parentFolderId", f.getParentFolderId());
        m.put("departmentId", f.getDepartmentId());
        m.put("ownerUserId", f.getOwnerUserId());
        m.put("isPersonal", f.getIsPersonal());
        m.put("createdAt", f.getCreatedAt());
        m.put("updatedAt", f.getUpdatedAt());
        return m;
    }

    private Map<String, Object> toFileMap(File f) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", f.getId());
        m.put("name", f.getName());
        m.put("folderId", f.getFolderId());
        m.put("uploadUserId", f.getUploadUserId());
        m.put("fileSize", f.getFileSize());
        m.put("mimeType", f.getMimeType());
        m.put("currentVersionId", f.getCurrentVersionId());
        m.put("createdAt", f.getCreatedAt());
        m.put("updatedAt", f.getUpdatedAt());
        if (f.getUploadUserId() != null) {
            userRepository.findById(f.getUploadUserId())
                    .ifPresent(u -> m.put("uploadUserName", u.getRealName()));
        }
        return m;
    }

    private Map<String, Object> toRecycleBinMap(RecycleBin r) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", r.getId());
        m.put("resourceType", r.getResourceType() != null ? r.getResourceType().name() : null);
        m.put("resourceId", r.getResourceId());
        m.put("originalPath", r.getOriginalPath());
        m.put("deletedBy", r.getDeletedBy());
        m.put("deletedTime", r.getDeletedTime());
        if (r.getDeletedBy() != null) {
            userRepository.findById(r.getDeletedBy())
                    .ifPresent(u -> m.put("deleterName", u.getRealName()));
        }
        return m;
    }

    private Map<String, Object> toShareMap(Share s) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", s.getId());
        m.put("shareToken", s.getShareToken());
        m.put("resourceType", s.getResourceType() != null ? s.getResourceType().name() : null);
        m.put("resourceId", s.getResourceId());
        m.put("targetType", s.getTargetType() != null ? s.getTargetType().name() : null);
        m.put("targetId", s.getTargetId());
        m.put("isActive", s.getIsActive());
        m.put("expireTime", s.getExpireTime());
        m.put("remark", s.getRemark());
        m.put("createdAt", s.getCreatedAt());
        m.put("shareUrl", "/share/" + s.getShareToken());

        if (s.getResourceType() == Share.ResourceType.file) {
            fileRepository.findById(s.getResourceId())
                    .ifPresent(f -> m.put("resourceName", f.getName()));
        } else {
            folderRepository.findById(s.getResourceId())
                    .ifPresent(f -> m.put("resourceName", f.getName()));
        }
        return m;
    }
}
