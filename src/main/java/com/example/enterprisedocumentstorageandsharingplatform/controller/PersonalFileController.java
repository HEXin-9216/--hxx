package com.example.enterprisedocumentstorageandsharingplatform.controller;

import com.example.enterprisedocumentstorageandsharingplatform.entity.File;
import com.example.enterprisedocumentstorageandsharingplatform.entity.Folder;
import com.example.enterprisedocumentstorageandsharingplatform.entity.Share;
import com.example.enterprisedocumentstorageandsharingplatform.entity.User;
import com.example.enterprisedocumentstorageandsharingplatform.repository.FileRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.FolderRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.ShareRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.UserRepository;
import com.example.enterprisedocumentstorageandsharingplatform.service.FileService;
import com.example.enterprisedocumentstorageandsharingplatform.service.FolderService;
import com.example.enterprisedocumentstorageandsharingplatform.service.RecycleBinService;
import com.example.enterprisedocumentstorageandsharingplatform.service.ShareService;
import com.example.enterprisedocumentstorageandsharingplatform.service.WatermarkService;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 员工私人文件控制器
 *
 * 权限说明：
 * - 每个普通员工有一个私人根文件夹（isPersonal=true, ownerUserId=当前用户ID）
 * - 只有文件主人（ownerUserId 匹配当前登录用户）可以访问私人文件
 * - 部门管理员和超级管理员无法查看任何员工的私人文件
 *
 * 所有接口路径前缀：/api/personal
 */
@RestController
@RequestMapping("/api/personal")
@RequiredArgsConstructor
public class PersonalFileController {

    private final FolderService folderService;
    private final FolderRepository folderRepository;
    private final FileService fileService;
    private final FileRepository fileRepository;
    private final UserRepository userRepository;
    private final RecycleBinService recycleBinService;
    private final ShareService shareService;
    private final ShareRepository shareRepository;
    private final WatermarkService watermarkService;

    // ==================== 辅助方法 ====================

    private Integer getSessionUserId(HttpSession session) {
        Object userId = session.getAttribute("userId");
        if (userId instanceof Integer) return (Integer) userId;
        if (userId instanceof Long) return ((Long) userId).intValue();
        return null;
    }

    /** 获取当前用户的私人根文件夹，如果不存在则自动创建 */
    private Folder getOrCreatePersonalRoot(Integer userId) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) return null;

        Folder root = null;
        if (user.getPersonalRootFolderId() != null) {
            root = folderRepository.findById(user.getPersonalRootFolderId()).orElse(null);
        }
        if (root == null) {
            String folderName = (user.getRealName() != null && !user.getRealName().isBlank())
                    ? user.getRealName() + " 的私人文件"
                    : user.getUsername() + " 的私人文件";
            root = folderService.create(folderName, null, user.getDepartmentId(), userId, true);
            user.setPersonalRootFolderId(root.getId());
            userRepository.save(user);
        }
        return root;
    }

    /** 验证文件夹属于当前用户 */
    private boolean isOwner(Folder folder, Integer userId) {
        return folder != null && Objects.equals(folder.getOwnerUserId(), userId);
    }

    /** 验证文件属于当前用户（通过文件夹ownerUserId） */
    private boolean isOwnerOfFile(File file, Integer userId) {
        if (file == null) return false;
        Folder folder = folderRepository.findById(file.getFolderId()).orElse(null);
        return isOwner(folder, userId);
    }

    // ==================== 根文件夹接口 ====================

    /**
     * 获取当前用户的私人根文件夹信息
     * GET /api/personal/root
     */
    @GetMapping("/root")
    public ResponseEntity<?> getPersonalRoot(HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        Folder root = getOrCreatePersonalRoot(userId);
        return ResponseEntity.ok(toFolderMap(root));
    }

    // ==================== 文件夹接口 ====================

    /**
     * 获取指定文件夹下的子文件夹列表
     * GET /api/personal/folders/{folderId}/children
     */
    @GetMapping("/folders/{folderId}/children")
    public ResponseEntity<?> getChildren(@PathVariable Integer folderId, HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        Folder folder = folderRepository.findById(folderId).orElse(null);
        if (folder == null) return ResponseEntity.status(404).body(Map.of("error", "文件夹不存在"));
        if (!isOwner(folder, userId)) return ResponseEntity.status(403).body(Map.of("error", "无权访问该文件夹"));

        List<Folder> children = folderService.getUserFolderChildren(userId, folderId);
        List<Map<String, Object>> result = children.stream()
                .map(this::toFolderMap)
                .collect(Collectors.toList());
        return ResponseEntity.ok(result);
    }

    /**
     * 在指定文件夹下创建新文件夹
     * POST /api/personal/folders/{parentFolderId}/create
     */
    @PostMapping("/folders/{parentFolderId}/create")
    public ResponseEntity<?> createFolder(
            @PathVariable Integer parentFolderId,
            @RequestBody Map<String, String> body,
            HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        Folder parent = folderRepository.findById(parentFolderId).orElse(null);
        if (parent == null) return ResponseEntity.status(404).body(Map.of("error", "父文件夹不存在"));
        if (!isOwner(parent, userId)) return ResponseEntity.status(403).body(Map.of("error", "无权在该文件夹下创建"));

        String name = body.get("name");
        if (name == null || name.isBlank()) return ResponseEntity.badRequest().body(Map.of("error", "文件夹名称不能为空"));

        User user = userRepository.findById(userId).orElse(null);
        Folder created = folderService.create(name, parentFolderId, user.getDepartmentId(), userId, true);
        return ResponseEntity.ok(toFolderMap(created));
    }

    /**
     * 重命名文件夹
     * PUT /api/personal/folders/{folderId}/rename
     */
    @PutMapping("/folders/{folderId}/rename")
    public ResponseEntity<?> renameFolder(
            @PathVariable Integer folderId,
            @RequestBody Map<String, String> body,
            HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        Folder folder = folderRepository.findById(folderId).orElse(null);
        if (folder == null) return ResponseEntity.status(404).body(Map.of("error", "文件夹不存在"));
        if (!isOwner(folder, userId)) return ResponseEntity.status(403).body(Map.of("error", "无权操作该文件夹"));

        String name = body.get("name");
        if (name == null || name.isBlank()) return ResponseEntity.badRequest().body(Map.of("error", "文件夹名称不能为空"));

        Folder updated = folderService.rename(folderId, name);
        return ResponseEntity.ok(toFolderMap(updated));
    }

    /**
     * 删除文件夹（包含所有子文件夹和文件，移入回收站）
     * DELETE /api/personal/folders/{folderId}
     */
    @DeleteMapping("/folders/{folderId}")
    public ResponseEntity<?> deleteFolder(@PathVariable Integer folderId, HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        Folder folder = folderRepository.findById(folderId).orElse(null);
        if (folder == null) return ResponseEntity.status(404).body(Map.of("error", "文件夹不存在"));
        if (!isOwner(folder, userId)) return ResponseEntity.status(403).body(Map.of("error", "无权删除该文件夹"));

        folderService.delete(folderId, userId);
        return ResponseEntity.ok(Map.of("message", "删除成功"));
    }

    // ==================== 文件接口 ====================

    /**
     * 获取指定文件夹下的文件列表
     * GET /api/personal/folders/{folderId}/files
     */
    @GetMapping("/folders/{folderId}/files")
    public ResponseEntity<?> getFiles(@PathVariable Integer folderId, HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        Folder folder = folderRepository.findById(folderId).orElse(null);
        if (folder == null) return ResponseEntity.status(404).body(Map.of("error", "文件夹不存在"));
        if (!isOwner(folder, userId)) return ResponseEntity.status(403).body(Map.of("error", "无权访问该文件夹"));

        List<File> files = fileRepository.findByFolderIdAndIsDeletedFalse(folderId);
        List<Map<String, Object>> result = files.stream()
                .map(this::toFileMap)
                .collect(Collectors.toList());
        return ResponseEntity.ok(result);
    }

    /**
     * 上传文件到指定文件夹
     * POST /api/personal/folders/{folderId}/upload
     */
    @PostMapping(value = "/folders/{folderId}/upload", consumes = "multipart/form-data")
    @Transactional
    public ResponseEntity<?> uploadFile(
            @PathVariable Integer folderId,
            @RequestParam("file") MultipartFile multipart,
            HttpSession session) throws IOException {
        Integer userId = getSessionUserId(session);
        System.out.println("[PERSONAL-UPLOAD] userId=" + userId + " folderId=" + folderId + " file=" + multipart.getOriginalFilename());
        if (userId == null) {
            System.out.println("[PERSONAL-UPLOAD] FAIL: userId is null, session=" + session.getId());
            return ResponseEntity.status(401).body(Map.of("error", "请先登录"));
        }

        Folder folder = folderRepository.findById(folderId).orElse(null);
        if (folder == null) {
            System.out.println("[PERSONAL-UPLOAD] FAIL: folder not found, folderId=" + folderId);
            return ResponseEntity.status(404).body(Map.of("error", "文件夹不存在"));
        }
        if (!isOwner(folder, userId)) {
            System.out.println("[PERSONAL-UPLOAD] FAIL: not owner, userId=" + userId + " folderOwner=" + folder.getOwnerUserId());
            return ResponseEntity.status(403).body(Map.of("error", "无权上传到该文件夹"));
        }

        System.out.println("[PERSONAL-UPLOAD] folder ok, calling fileService.upload...");
        FileService.UploadResult result = fileService.upload(multipart, folderId, userId);
        System.out.println("[PERSONAL-UPLOAD] result: requiresApproval=" + result.isRequiresApproval() + " fileId=" + result.getFileId() + " approvalId=" + result.getApprovalId() + " msg=" + result.getMessage());
        if (result.isRequiresApproval()) {
            return ResponseEntity.ok(result);
        }
        if (result.getFileId() == null) {
            System.out.println("[PERSONAL-UPLOAD] FAIL: fileId is null, msg=" + result.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", result.getMessage()));
        }
        File saved = fileRepository.findById(result.getFileId()).orElse(null);
        System.out.println("[PERSONAL-UPLOAD] saved file: " + (saved != null ? saved.getName() : "null"));
        return ResponseEntity.ok(toFileMap(saved));
    }

    /**
     * 下载文件
     * GET /api/personal/files/{fileId}/download
     */
    @GetMapping("/files/{fileId}/download")
    public ResponseEntity<?> downloadFile(@PathVariable Integer fileId, HttpSession session) throws IOException {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        File file = fileRepository.findById(fileId).orElse(null);
        if (file == null) return ResponseEntity.status(404).body(Map.of("error", "文件不存在"));
        if (!isOwnerOfFile(file, userId)) return ResponseEntity.status(403).body(Map.of("error", "无权下载该文件"));

        byte[] content = fileService.download(fileId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.getName() + "\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(content.length)
                .body(content);
    }

    /**
     * 获取文件预览内容
     * GET /api/personal/files/{fileId}/preview
     */
    @GetMapping("/files/{fileId}/preview")
    public ResponseEntity<?> previewFile(@PathVariable Integer fileId, HttpSession session) throws IOException {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        File file = fileRepository.findById(fileId).orElse(null);
        if (file == null) return ResponseEntity.status(404).body(Map.of("error", "文件不存在"));
        if (!isOwnerOfFile(file, userId)) return ResponseEntity.status(403).body(Map.of("error", "无权预览该文件"));

        String mime = file.getMimeType() != null ? file.getMimeType() : "application/octet-stream";
        String name = file.getName().toLowerCase();

        // Word 文档：提取为带水印的 HTML 内嵌展示（参考 FileController）
        if (isWordDocument(mime, name)) {
            String watermarkText = buildPersonalWatermarkText(userId);
            String html = fileService.extractWordText(fileId, watermarkText);
            return ResponseEntity.ok()
                    .contentType(MediaType.TEXT_HTML)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename*=UTF-8''" + urlEncode(file.getName()))
                    .body(html.getBytes(StandardCharsets.UTF_8));
        }

        // Excel 文档：提取为带水印的 HTML 内嵌展示（参考 FileController）
        if (isExcelDocument(mime, name)) {
            String watermarkText = buildPersonalWatermarkText(userId);
            String html = fileService.extractExcelText(fileId, watermarkText);
            return ResponseEntity.ok()
                    .contentType(MediaType.TEXT_HTML)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename*=UTF-8''" + urlEncode(file.getName()))
                    .body(html.getBytes(StandardCharsets.UTF_8));
        }

        byte[] content = fileService.preview(fileId);

        // 加水印（图片 + PDF），参考 FileController 的实现
        try {
            if (mime.startsWith("image/")) {
                String watermarkText = buildPersonalWatermarkText(userId);
                content = watermarkService.overlayImage(content, watermarkText);
                // 水印后是 PNG，统一改为 image/png 让浏览器正确识别
                mime = "image/png";
            } else if (mime.equals("application/pdf")) {
                String watermarkText = buildPersonalWatermarkText(userId);
                content = watermarkService.overlayPdf(content, watermarkText);
            }
        } catch (Exception e) {
            // 水印失败不阻塞预览，返回原始内容
        }

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(mime))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename*=UTF-8''" + urlEncode(file.getName()))
                .body(content);
    }

    private boolean isWordDocument(String mimeType, String name) {
        if (mimeType != null) {
            if (mimeType.equals("application/msword")) return true;
            if (mimeType.equals("application/vnd.openxmlformats-officedocument.wordprocessingml.document")) return true;
        }
        return name.endsWith(".doc") || name.endsWith(".docx");
    }

    private boolean isExcelDocument(String mimeType, String name) {
        if (mimeType != null) {
            if (mimeType.equals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) return true;
            if (mimeType.equals("application/vnd.ms-excel")) return true;
        }
        return name.endsWith(".xlsx") || name.endsWith(".xls");
    }

    /** 个人文件水印文本：{realName} · {time} */
    private String buildPersonalWatermarkText(Integer userId) {
        String user = "user-" + userId;
        if (userId != null) {
            User u = userRepository.findById(userId).orElse(null);
            if (u != null) {
                user = u.getRealName() != null && !u.getRealName().isEmpty() ? u.getRealName() : u.getUsername();
            }
        }
        return user + " · " + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
    }

    private String urlEncode(String s) {
        try {
            return java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20");
        } catch (Exception e) {
            return s;
        }
    }

    /**
     * 获取文件文本内容（用于在线编辑）
     * GET /api/personal/files/{fileId}/content
     */
    @GetMapping(value = "/files/{fileId}/content", produces = "text/plain; charset=UTF-8")
    public ResponseEntity<?> getFileContent(@PathVariable Integer fileId, HttpSession session) throws IOException {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body("请先登录");

        File file = fileRepository.findById(fileId).orElse(null);
        if (file == null) return ResponseEntity.status(404).body("文件不存在");
        if (!isOwnerOfFile(file, userId)) return ResponseEntity.status(403).body("无权访问该文件");

        String content = fileService.getFileContent(fileId);
        return ResponseEntity.ok(content);
    }

    /**
     * 保存文件文本内容（在线编辑后保存）
     * PUT /api/personal/files/{fileId}/content
     */
    @PutMapping("/files/{fileId}/content")
    public ResponseEntity<?> saveFileContent(
            @PathVariable Integer fileId,
            @RequestBody Map<String, Object> body,
            HttpSession session) throws IOException {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        File file = fileRepository.findById(fileId).orElse(null);
        if (file == null) return ResponseEntity.status(404).body(Map.of("error", "文件不存在"));
        if (!isOwnerOfFile(file, userId)) return ResponseEntity.status(403).body(Map.of("error", "无权编辑该文件"));

        String content = body.get("content") != null ? body.get("content").toString() : "";
        File updated = fileService.saveFileContent(fileId, content, userId);
        return ResponseEntity.ok(toFileMap(updated));
    }

    /**
     * 判断文件是否可预览
     * GET /api/personal/files/{fileId}/previewable
     */
    @GetMapping("/files/{fileId}/previewable")
    public ResponseEntity<?> isPreviewable(@PathVariable Integer fileId, HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        File file = fileRepository.findById(fileId).orElse(null);
        if (file == null) return ResponseEntity.status(404).body(Map.of("error", "文件不存在"));
        if (!isOwnerOfFile(file, userId)) return ResponseEntity.status(403).body(Map.of("error", "无权访问该文件"));

        boolean previewable = fileService.isPreviewable(file.getMimeType(), file.getName());
        boolean editable = fileService.isEditable(file.getMimeType(), file.getName());
        return ResponseEntity.ok(Map.of("previewable", previewable, "editable", editable));
    }

    /**
     * 重命名文件
     * PUT /api/personal/files/{fileId}/rename
     */
    @PutMapping("/files/{fileId}/rename")
    public ResponseEntity<?> renameFile(
            @PathVariable Integer fileId,
            @RequestBody Map<String, String> body,
            HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        File file = fileRepository.findById(fileId).orElse(null);
        if (file == null) return ResponseEntity.status(404).body(Map.of("error", "文件不存在"));
        if (!isOwnerOfFile(file, userId)) return ResponseEntity.status(403).body(Map.of("error", "无权重命名该文件"));

        String name = body.get("name");
        if (name == null || name.isBlank()) return ResponseEntity.badRequest().body(Map.of("error", "文件名不能为空"));

        File updated = fileService.rename(fileId, name);
        return ResponseEntity.ok(toFileMap(updated));
    }

    /**
     * 删除文件（移入回收站）
     * DELETE /api/personal/files/{fileId}
     */
    @DeleteMapping("/files/{fileId}")
    public ResponseEntity<?> deleteFile(@PathVariable Integer fileId, HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        File file = fileRepository.findById(fileId).orElse(null);
        if (file == null) return ResponseEntity.status(404).body(Map.of("error", "文件不存在"));
        if (!isOwnerOfFile(file, userId)) return ResponseEntity.status(403).body(Map.of("error", "无权删除该文件"));

        fileService.delete(fileId, userId);
        return ResponseEntity.ok(Map.of("message", "删除成功"));
    }

    // ==================== 回收站接口 ====================

    /**
     * 获取当前用户的私人文件回收站
     * GET /api/personal/recycle-bin
     */
    @GetMapping("/recycle-bin")
    public ResponseEntity<?> getRecycleBin(HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        // 获取用户私人根文件夹下的所有文件夹ID
        List<Folder> personalFolders = folderRepository.findByOwnerUserIdAndIsPersonalTrue(userId);
        List<Integer> personalFolderIds = personalFolders.stream().map(Folder::getId).collect(Collectors.toList());

        // 获取这些文件夹中的已删除文件
        List<Map<String, Object>> deletedFiles = new ArrayList<>();
        for (Integer folderId : personalFolderIds) {
            List<File> files = fileRepository.findAll().stream()
                    .filter(f -> Objects.equals(f.getFolderId(), folderId) && Boolean.TRUE.equals(f.getIsDeleted()))
                    .collect(Collectors.toList());
            for (File f : files) {
                Map<String, Object> item = new HashMap<>();
                item.put("id", f.getId());
                item.put("name", f.getName());
                item.put("fileSize", f.getFileSize());
                item.put("mimeType", f.getMimeType());
                item.put("deletedAt", f.getUpdatedAt());
                item.put("type", "file");
                deletedFiles.add(item);
            }
        }

        return ResponseEntity.ok(deletedFiles);
    }

    /**
     * 从回收站恢复文件
     * POST /api/personal/recycle-bin/{fileId}/restore
     */
    @PostMapping("/recycle-bin/{fileId}/restore")
    public ResponseEntity<?> restoreFile(@PathVariable Integer fileId, HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        File file = fileRepository.findById(fileId).orElse(null);
        if (file == null) return ResponseEntity.status(404).body(Map.of("error", "文件不存在"));
        if (!isOwnerOfFile(file, userId)) return ResponseEntity.status(403).body(Map.of("error", "无权恢复该文件"));

        file.setIsDeleted(false);
        fileRepository.save(file);
        return ResponseEntity.ok(Map.of("message", "恢复成功"));
    }

    /**
     * 彻底删除回收站中的文件
     * DELETE /api/personal/recycle-bin/{fileId}
     */
    @DeleteMapping("/recycle-bin/{fileId}")
    public ResponseEntity<?> permanentlyDeleteFile(@PathVariable Integer fileId, HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        File file = fileRepository.findById(fileId).orElse(null);
        if (file == null) return ResponseEntity.status(404).body(Map.of("error", "文件不存在"));
        if (!isOwnerOfFile(file, userId)) return ResponseEntity.status(403).body(Map.of("error", "无权删除该文件"));

        fileRepository.delete(file);
        return ResponseEntity.ok(Map.of("message", "已彻底删除"));
    }

    // ==================== 分享接口（私人文件，仅普通员工使用，不走审批流程） ====================

    /**
     * 生成分享链接（私人文件专享，直接生成，无需审批）
     * POST /api/personal/share
     */
    @PostMapping("/share")
    public ResponseEntity<?> createShare(
            @RequestBody Map<String, Object> body,
            HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        String resourceTypeStr = body.get("resourceType") != null ? body.get("resourceType").toString() : "";
        Integer resourceId = body.get("resourceId") != null ? ((Number) body.get("resourceId")).intValue() : null;

        if (resourceId == null) return ResponseEntity.badRequest().body(Map.of("error", "资源ID不能为空"));

        // 校验资源归属
        Share.ResourceType resourceType;
        try {
            resourceType = Share.ResourceType.valueOf(resourceTypeStr.toLowerCase());
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", "无效的资源类型"));
        }

        if (resourceType == Share.ResourceType.file) {
            File file = fileRepository.findById(resourceId).orElse(null);
            if (file == null) return ResponseEntity.status(404).body(Map.of("error", "文件不存在"));
            if (!isOwnerOfFile(file, userId)) return ResponseEntity.status(403).body(Map.of("error", "无权分享该文件"));
        } else {
            Folder folder = folderRepository.findById(resourceId).orElse(null);
            if (folder == null) return ResponseEntity.status(404).body(Map.of("error", "文件夹不存在"));
            if (!isOwner(folder, userId)) return ResponseEntity.status(403).body(Map.of("error", "无权分享该文件夹"));
        }

        // 解析有效期
        java.time.LocalDateTime expireTime = null;
        Object expireObj = body.get("expireTime");
        if (expireObj != null && !expireObj.toString().isBlank()) {
            try {
                expireTime = java.time.LocalDateTime.parse(expireObj.toString());
            } catch (Exception ignored) {}
        }

        String password = body.get("password") != null ? body.get("password").toString() : null;
        String remark = body.get("remark") != null ? body.get("remark").toString() : null;

        Share share = shareService.createShare(userId, resourceType, resourceId, expireTime, password, remark);
        Map<String, Object> result = new HashMap<>();
        result.put("id", share.getId());
        result.put("shareToken", share.getShareToken());
        result.put("shareUrl", "/share/" + share.getShareToken());
        result.put("expireTime", share.getExpireTime());
        result.put("hasPassword", share.getSharePassword() != null && !share.getSharePassword().isEmpty());
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    /**
     * 获取我创建的私人文件分享列表
     * GET /api/personal/shares
     */
    @GetMapping("/shares")
    public ResponseEntity<?> getMyShares(HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        List<Share> allShares = shareRepository.findByCreatedBy(userId);
        List<Map<String, Object>> result = allShares.stream().map(s -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", s.getId());
            m.put("shareToken", s.getShareToken());
            m.put("shareUrl", "/share/" + s.getShareToken());
            m.put("resourceType", s.getResourceType().name());
            m.put("resourceId", s.getResourceId());
            m.put("expireTime", s.getExpireTime());
            m.put("hasPassword", s.getSharePassword() != null && !s.getSharePassword().isEmpty());
            m.put("isActive", s.getIsActive());
            m.put("remark", s.getRemark());
            m.put("createdAt", s.getCreatedAt());
            // 获取资源名称
            if (s.getResourceType() == Share.ResourceType.file) {
                fileRepository.findById(s.getResourceId()).ifPresent(f -> m.put("resourceName", f.getName()));
            } else {
                folderRepository.findById(s.getResourceId()).ifPresent(f -> m.put("resourceName", f.getName()));
            }
            return m;
        }).collect(Collectors.toList());
        return ResponseEntity.ok(result);
    }

    /**
     * 取消分享
     * DELETE /api/personal/share/{shareId}
     */
    @DeleteMapping("/share/{shareId}")
    public ResponseEntity<?> cancelShare(@PathVariable Integer shareId, HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        try {
            shareService.cancelShare(shareId, userId);
            return ResponseEntity.ok(Map.of("message", "分享已取消"));
        } catch (ShareService.ShareException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // ==================== 辅助转换方法 ====================

    private Map<String, Object> toFolderMap(Folder f) {
        if (f == null) return Map.of();
        Map<String, Object> m = new HashMap<>();
        m.put("id", f.getId());
        m.put("name", f.getName());
        m.put("parentFolderId", f.getParentFolderId());
        m.put("ownerUserId", f.getOwnerUserId());
        m.put("isPersonal", f.getIsPersonal());
        m.put("createdAt", f.getCreatedAt());
        m.put("updatedAt", f.getUpdatedAt());
        return m;
    }

    private Map<String, Object> toFileMap(File f) {
        if (f == null) return Map.of();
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
}
