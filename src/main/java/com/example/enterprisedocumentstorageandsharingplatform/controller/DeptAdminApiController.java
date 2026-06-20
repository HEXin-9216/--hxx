package com.example.enterprisedocumentstorageandsharingplatform.controller;

import com.example.enterprisedocumentstorageandsharingplatform.entity.*;
import com.example.enterprisedocumentstorageandsharingplatform.repository.*;
import com.example.enterprisedocumentstorageandsharingplatform.service.DeptAdminService;
import com.example.enterprisedocumentstorageandsharingplatform.service.FileService;
import com.example.enterprisedocumentstorageandsharingplatform.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/dept-admin")
@RequiredArgsConstructor
public class DeptAdminApiController {

    private final DeptAdminService deptAdminService;
    private final FileService fileService;
    private final UserService userService;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final ShareRepository shareRepository;
    private final FileRepository fileRepository;
    private final FolderRepository folderRepository;

    // ========================
    // 辅助方法
    // ========================

    private Integer getSessionUserId(HttpSession session) {
        Object userId = session.getAttribute("userId");
        if (userId == null) return null;
        if (userId instanceof Integer) return (Integer) userId;
        if (userId instanceof Long) return ((Long) userId).intValue();
        return null;
    }

    private User getSessionUser(HttpSession session) {
        Integer userId = getSessionUserId(session);
        if (userId == null) return null;
        return userRepository.findById(userId).orElse(null);
    }

    private Integer getDepartmentId(HttpSession session) {
        User user = getSessionUser(session);
        if (user == null) return null;
        return user.getDepartmentId();
    }

    private boolean isDeptAdmin(HttpSession session) {
        Object role = session.getAttribute("role");
        return "dept_admin".equals(role);
    }

    private ResponseEntity<?> unauthorized() {
        return ResponseEntity.status(401).body(Map.of("error", "请先登录或无权限访问"));
    }

    // ========================
    // 1. 用户管理 API
    // ========================

    @GetMapping("/users")
    public ResponseEntity<?> listUsers(
            @RequestParam(required = false) String keyword,
            HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        if (deptId == null) return unauthorized();

        List<User> users = keyword != null && !keyword.isBlank()
                ? deptAdminService.searchDepartmentUsers(deptId, keyword)
                : deptAdminService.getDepartmentUsers(deptId);

        List<Map<String, Object>> result = users.stream().map(this::toUserMap).toList();
        return ResponseEntity.ok(result);
    }

    @PostMapping("/users/{userId}/unlock")
    public ResponseEntity<?> unlockUser(@PathVariable Integer userId, HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        if (deptId == null) return unauthorized();

        // 安全检查：确认要解锁的用户属于本部门
        User target = userRepository.findById(userId).orElse(null);
        if (target == null) return ResponseEntity.badRequest().body(Map.of("error", "用户不存在"));
        if (!deptId.equals(target.getDepartmentId())) {
            return ResponseEntity.status(403).body(Map.of("error", "无权操作该用户"));
        }

        deptAdminService.unlockUser(userId);
        return ResponseEntity.ok(Map.of("message", "解锁成功"));
    }

    // ========================
    // 2. 文件夹管理 API
    // ========================

    @GetMapping("/folders/root")
    public ResponseEntity<?> getRootFolders(HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        if (deptId == null) return unauthorized();

        List<Folder> folders = deptAdminService.getDepartmentRootFolders(deptId);
        return ResponseEntity.ok(folders.stream().map(this::toFolderMap).toList());
    }

    @GetMapping("/folders/{folderId}/children")
    public ResponseEntity<?> getFolderChildren(@PathVariable Integer folderId, HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        if (deptId == null) return unauthorized();

        List<Folder> folders = deptAdminService.getDepartmentSubFolders(deptId, folderId);
        return ResponseEntity.ok(folders.stream().map(this::toFolderMap).toList());
    }

    @GetMapping("/folders/{folderId}/breadcrumb")
    public ResponseEntity<?> getBreadcrumb(@PathVariable Integer folderId, HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        if (deptId == null) return unauthorized();

        List<Folder> breadcrumb = deptAdminService.getBreadcrumb(deptId, folderId);
        return ResponseEntity.ok(breadcrumb.stream().map(this::toFolderMap).toList());
    }

    @PostMapping("/folders")
    public ResponseEntity<?> createFolder(
            @RequestBody Map<String, Object> body,
            HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        Integer userId = getSessionUserId(session);
        if (deptId == null || userId == null) return unauthorized();

        String name = (String) body.get("name");
        Integer parentFolderId = body.get("parentFolderId") != null
                ? ((Number) body.get("parentFolderId")).intValue() : null;

        if (name == null || name.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "文件夹名称不能为空"));
        }

        Folder folder = deptAdminService.createFolder(name, parentFolderId, deptId, userId);
        return ResponseEntity.ok(Map.of(
                "message", "创建成功",
                "folder", toFolderMap(folder)
        ));
    }

    @PutMapping("/folders/{folderId}")
    public ResponseEntity<?> renameFolder(
            @PathVariable Integer folderId,
            @RequestBody Map<String, Object> body,
            HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        Integer userId = getSessionUserId(session);
        if (deptId == null || userId == null) return unauthorized();

        String name = (String) body.get("name");
        if (name == null || name.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "文件夹名称不能为空"));
        }

        Folder folder = deptAdminService.renameFolder(folderId, name, userId, deptId);
        return ResponseEntity.ok(toFolderMap(folder));
    }

    @DeleteMapping("/folders/{folderId}")
    public ResponseEntity<?> deleteFolder(@PathVariable Integer folderId, HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        Integer userId = getSessionUserId(session);
        if (deptId == null || userId == null) return unauthorized();

        deptAdminService.deleteFolder(folderId, userId, deptId);
        return ResponseEntity.ok(Map.of("message", "删除成功"));
    }

    // ========================
    // 3. 文件管理 API
    // ========================

    @GetMapping("/files")
    public ResponseEntity<?> listFiles(
            @RequestParam(required = false) Integer folderId,
            HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        if (deptId == null) return unauthorized();

        List<File> files = deptAdminService.getDepartmentFilesByFolder(deptId, folderId);
        return ResponseEntity.ok(files.stream().map(this::toFileMap).toList());
    }

    @GetMapping("/files/all")
    public ResponseEntity<?> listAllDepartmentFiles(HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        if (deptId == null) return unauthorized();

        List<File> files = deptAdminService.getDepartmentFilesRecursive(deptId, null);
        return ResponseEntity.ok(files.stream().map(this::toFileMap).toList());
    }

    @PostMapping(value = "/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> uploadFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false, defaultValue = "0") Integer folderId,
            HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        Integer userId = getSessionUserId(session);
        if (deptId == null || userId == null) return unauthorized();

        try {
            File uploaded = deptAdminService.uploadToDepartment(file, folderId, userId, deptId);
            return ResponseEntity.ok(toFileMap(uploaded));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (IOException e) {
            return ResponseEntity.status(500).body(Map.of("error", "上传失败: " + e.getMessage()));
        }
    }

    @GetMapping("/files/{fileId}")
    public ResponseEntity<?> getFileInfo(@PathVariable Integer fileId, HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        if (deptId == null) return unauthorized();

        try {
            File file = deptAdminService.getFileInfo(fileId, deptId);
            return ResponseEntity.ok(toFileMap(file));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/files/{fileId}/info")
    public ResponseEntity<?> fileInfo(@PathVariable Integer fileId, HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        if (deptId == null) return unauthorized();

        try {
            File file = deptAdminService.getFileInfo(fileId, deptId);
            String mimeType = file.getMimeType();
            Map<String, Object> info = new java.util.HashMap<>();
            info.put("name", file.getName());
            info.put("mimeType", mimeType);
            info.put("previewable", isPreviewable(mimeType));
            info.put("size", file.getFileSize());
            return ResponseEntity.ok(info);
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    private boolean isPreviewable(String mimeType) {
        if (mimeType == null) return false;
        return mimeType.startsWith("image/") ||
               mimeType.equals("application/pdf") ||
               mimeType.equals("text/plain") ||
               mimeType.equals("text/html") ||
               mimeType.equals("text/css") ||
               mimeType.equals("text/javascript") ||
               mimeType.equals("application/javascript") ||
               mimeType.equals("application/json") ||
               mimeType.equals("application/xml") ||
               mimeType.equals("text/xml") ||
               mimeType.equals("image/svg+xml") ||
               mimeType.equals("application/msword") ||
               mimeType.equals("application/vnd.openxmlformats-officedocument.wordprocessingml.document") ||
               mimeType.equals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") ||
               mimeType.equals("application/vnd.ms-excel");
    }

    private boolean isTextLike(String mimeType) {
        if (mimeType == null) return false;
        return mimeType.startsWith("text/") ||
               mimeType.contains("json") ||
               mimeType.contains("xml") ||
               mimeType.contains("javascript");
    }

    @GetMapping("/files/{fileId}/preview")
    public ResponseEntity<?> previewFile(@PathVariable Integer fileId,
            @RequestParam(required = false) Integer userId,
            HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        if (deptId == null) return unauthorized();

        String watermarkText = buildWatermarkText(userId);

        try {
            File file = deptAdminService.getFileInfo(fileId, deptId);
            String name = file.getName().toLowerCase();
            String mimeType = file.getMimeType() != null ? file.getMimeType().toLowerCase() : "";

            // Word 文档：提取文本内容
            if (isWordDocument(mimeType, name)) {
                String text = fileService.extractWordText(fileId, watermarkText);
                return ResponseEntity.ok()
                        .contentType(MediaType.TEXT_HTML)
                        .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                        .body(text.getBytes(StandardCharsets.UTF_8));
            }

            // Excel 文档：提取表格内容
            if (isExcelDocument(mimeType, name)) {
                String html = fileService.extractExcelText(fileId, watermarkText);
                return ResponseEntity.ok()
                        .contentType(MediaType.TEXT_HTML)
                        .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                        .body(html.getBytes(StandardCharsets.UTF_8));
            }

            // 其他文件：直接返回原始字节
            byte[] bytes = deptAdminService.previewFile(fileId, deptId);
            MediaType mediaType = parseMediaType(file.getMimeType());
            return ResponseEntity.ok()
                    .contentType(mediaType)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename*=UTF-8''" + urlencode(file.getName()))
                    .body(bytes);
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (IOException e) {
            String msg = e.getMessage();
            if (msg != null && (msg.contains("解密失败") || msg.contains("Tag mismatch") ||
                    msg.contains("BadPaddingException") || msg.contains("文件不存在"))) {
                return ResponseEntity.status(500).body(Map.of("error", "预览失败：" + msg));
            }
            return ResponseEntity.status(500).body(Map.of("error", msg != null ? msg : "预览失败"));
        }
    }

    private String buildWatermarkText(Integer userId) {
        if (userId == null) return "部门管理员 · " + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        return "部门管理员 · " + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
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

    private MediaType parseMediaType(String mimeType) {
        if (mimeType == null) return MediaType.APPLICATION_OCTET_STREAM;
        try {
            return MediaType.parseMediaType(mimeType);
        } catch (Exception e) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }

    @GetMapping(value = "/files/{fileId}/download", produces = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<ByteArrayResource> downloadFile(@PathVariable Integer fileId, HttpSession session) {
        if (!isDeptAdmin(session)) return ResponseEntity.status(401).build();
        Integer deptId = getDepartmentId(session);
        Integer userId = getSessionUserId(session);
        if (deptId == null || userId == null) return ResponseEntity.status(401).build();

        try {
            File file = deptAdminService.getFileInfo(fileId, deptId);
            byte[] bytes = deptAdminService.downloadFile(fileId, userId, deptId);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename*=UTF-8''" + urlencode(file.getName()))
                    .body(new ByteArrayResource(bytes));
        } catch (IllegalStateException | IOException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @PutMapping("/files/{fileId}")
    public ResponseEntity<?> renameFile(
            @PathVariable Integer fileId,
            @RequestBody Map<String, Object> body,
            HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        Integer userId = getSessionUserId(session);
        if (deptId == null || userId == null) return unauthorized();

        String name = (String) body.get("name");
        if (name == null || name.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "文件名不能为空"));
        }

        try {
            File file = deptAdminService.renameFile(fileId, name, userId, deptId);
            return ResponseEntity.ok(toFileMap(file));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @DeleteMapping("/files/{fileId}")
    public ResponseEntity<?> deleteFile(@PathVariable Integer fileId, HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        Integer userId = getSessionUserId(session);
        if (deptId == null || userId == null) return unauthorized();

        try {
            deptAdminService.deleteFile(fileId, userId, deptId);
            return ResponseEntity.ok(Map.of("message", "删除成功"));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // 在线编辑
    @GetMapping(value = "/files/{fileId}/content", produces = "text/plain; charset=UTF-8")
    public ResponseEntity<String> getFileContent(@PathVariable Integer fileId, HttpSession session) {
        if (!isDeptAdmin(session)) return ResponseEntity.status(401).build();
        Integer deptId = getDepartmentId(session);
        if (deptId == null) return ResponseEntity.status(401).build();

        try {
            String content = deptAdminService.getFileContent(fileId, deptId);
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType("text/plain; charset=UTF-8"))
                    .body(content);
        } catch (IOException e) {
            return ResponseEntity.status(500).build();
        }
    }

    @PutMapping("/files/{fileId}/content")
    public ResponseEntity<?> saveFileContent(
            @PathVariable Integer fileId,
            @RequestBody Map<String, Object> body,
            HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        Integer userId = getSessionUserId(session);
        if (deptId == null || userId == null) return unauthorized();

        String content = (String) body.get("content");
        if (content == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "内容不能为空"));
        }

        try {
            File file = deptAdminService.saveFileContent(fileId, content, userId, deptId);
            return ResponseEntity.ok(toFileMap(file));
        } catch (IllegalStateException | IOException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // 判断文件是否可编辑
    @GetMapping("/files/{fileId}/editable")
    public ResponseEntity<?> isEditable(@PathVariable Integer fileId, HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        if (deptId == null) return unauthorized();

        try {
            File file = deptAdminService.getFileInfo(fileId, deptId);
            boolean editable = isTextEditable(file.getMimeType(), file.getName());
            return ResponseEntity.ok(Map.of("editable", editable));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // ========================
    // 4. 文件搜索 API
    // ========================

    @GetMapping("/files/search")
    public ResponseEntity<?> searchFiles(
            @RequestParam String keyword,
            HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        if (deptId == null) return unauthorized();

        List<File> results = deptAdminService.searchDepartmentFiles(deptId, keyword);
        return ResponseEntity.ok(results.stream().map(this::toFileMap).toList());
    }

    // ========================
    // 5. 版本管理 API
    // ========================

    @GetMapping("/files/{fileId}/versions")
    public ResponseEntity<?> getFileVersions(@PathVariable Integer fileId, HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        if (deptId == null) return unauthorized();

        try {
            List<FileVersion> versions = deptAdminService.getFileVersions(fileId, deptId);
            return ResponseEntity.ok(versions.stream().map(this::toVersionMap).toList());
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/files/{fileId}/versions/{versionId}/rollback")
    public ResponseEntity<?> rollbackVersion(
            @PathVariable Integer fileId,
            @PathVariable Integer versionId,
            HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        Integer userId = getSessionUserId(session);
        if (deptId == null || userId == null) return unauthorized();

        try {
            File file = deptAdminService.rollbackFileVersion(fileId, versionId, userId, deptId);
            return ResponseEntity.ok(toFileMap(file));
        } catch (IllegalStateException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (IOException e) {
            return ResponseEntity.status(500).body(Map.of("error", "版本回滚失败"));
        }
    }

    // ========================
    // 6. 回收站 API
    // ========================

    @GetMapping("/recycle-bin")
    public ResponseEntity<?> listRecycleBin(HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        if (deptId == null) return unauthorized();

        List<RecycleBin> records = deptAdminService.getDepartmentRecycleBin(deptId);
        List<Map<String, Object>> result = records.stream().map(this::toRecycleBinMap).toList();
        return ResponseEntity.ok(result);
    }

    @PostMapping("/recycle-bin/{id}/restore")
    public ResponseEntity<?> restoreRecycleBin(@PathVariable Integer id, HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        Integer userId = getSessionUserId(session);
        if (deptId == null || userId == null) return unauthorized();

        try {
            deptAdminService.restoreRecycleBinItem(id, userId, deptId);
            return ResponseEntity.ok(Map.of("message", "恢复成功"));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @DeleteMapping("/recycle-bin/{id}")
    public ResponseEntity<?> permanentlyDeleteRecycleBin(@PathVariable Integer id, HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        Integer userId = getSessionUserId(session);
        if (deptId == null || userId == null) return unauthorized();

        try {
            deptAdminService.permanentlyDeleteRecycleBinItem(id, userId, deptId);
            return ResponseEntity.ok(Map.of("message", "彻底删除成功"));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // ========================
    // 7. 统计 API
    // ========================

    @GetMapping("/stats")
    public ResponseEntity<?> getStats(HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer deptId = getDepartmentId(session);
        if (deptId == null) return unauthorized();

        Map<String, Object> stats = deptAdminService.getDepartmentStats(deptId);
        return ResponseEntity.ok(stats);
    }

    // ========================
    // 8. 部门信息 API
    // ========================

    @GetMapping("/me")
    public ResponseEntity<?> getMe(HttpSession session) {
        User user = getSessionUser(session);
        if (user == null) return unauthorized();

        Map<String, Object> result = new HashMap<>();
        result.put("userId", user.getId());
        result.put("username", user.getUsername());
        result.put("realName", user.getRealName());
        result.put("role", user.getRole() != null ? user.getRole().name() : null);
        result.put("departmentId", user.getDepartmentId());

        if (user.getDepartmentId() != null) {
            departmentRepository.findById(user.getDepartmentId())
                    .ifPresent(dept -> result.put("departmentName", dept.getName()));
        }
        return ResponseEntity.ok(result);
    }

    @PutMapping("/me")
    public ResponseEntity<?> updateMyProfile(@RequestBody Map<String, Object> body, HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer userId = getSessionUserId(session);
        if (userId == null) return unauthorized();

        String username = body.containsKey("username") ? String.valueOf(body.get("username")) : null;
        String realName = body.containsKey("realName") ? String.valueOf(body.get("realName")) : null;
        String oldPassword = body.containsKey("oldPassword") ? String.valueOf(body.get("oldPassword")) : null;
        String newPassword = body.containsKey("newPassword") ? String.valueOf(body.get("newPassword")) : null;

        User user = userRepository.findById(userId).orElse(null);
        if (user == null) return ResponseEntity.status(404).body(Map.of("error", "用户不存在"));

        if (username != null) {
            username = username.trim();
            if (username.isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "用户名不能为空"));
            }
            userRepository.findByUsername(username).ifPresent(existing -> {
                if (!existing.getId().equals(userId)) {
                    throw new IllegalArgumentException("用户名已存在");
                }
            });
            user.setUsername(username);
        }

        if (realName != null) {
            user.setRealName(realName.trim());
        }

        if (newPassword != null && !newPassword.isEmpty()) {
            if (oldPassword == null || oldPassword.isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "请填写当前密码"));
            }
            if (!userService.matches(oldPassword, user.getPassword())) {
                return ResponseEntity.badRequest().body(Map.of("error", "当前密码错误"));
            }
            if (newPassword.length() < 6) {
                return ResponseEntity.badRequest().body(Map.of("error", "新密码长度不能少于6位"));
            }
            user.setPassword(userService.encodePassword(newPassword));
        }

        User saved = userRepository.save(user);
        Map<String, Object> result = new HashMap<>();
        result.put("userId", saved.getId());
        result.put("username", saved.getUsername());
        result.put("realName", saved.getRealName());
        result.put("role", saved.getRole() != null ? saved.getRole().name() : null);
        result.put("departmentId", saved.getDepartmentId());
        if (saved.getDepartmentId() != null) {
            departmentRepository.findById(saved.getDepartmentId())
                    .ifPresent(dept -> result.put("departmentName", dept.getName()));
        }
        return ResponseEntity.ok(result);
    }

    // ========================
    // 9. 员工个人文件访问 - 已禁用
    // 部门管理员不能查看员工的个人文件夹，只能查看部门共享文件夹
    // ========================

    @Deprecated
    @GetMapping("/employees/{userId}/personal-history")
    public ResponseEntity<?> getEmployeePersonalHistory(
            @PathVariable Integer userId,
            HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        return ResponseEntity.status(403).body(Map.of("error", "部门管理员无权访问员工个人文件夹"));
    }

    // ========================
    // 10. 员工个人文件夹只读浏览 - 已禁用
    // ========================

    @Deprecated
    @GetMapping("/employees/{userId}/personal-folders")
    public ResponseEntity<?> getEmployeePersonalFolders(
            @PathVariable Integer userId,
            HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        return ResponseEntity.status(403).body(Map.of("error", "部门管理员无权访问员工个人文件夹"));
    }

    @Deprecated
    @GetMapping("/employees/{userId}/personal-folders/{parentFolderId}/children")
    public ResponseEntity<?> getEmployeePersonalFolderChildren(
            @PathVariable Integer userId,
            @PathVariable Integer parentFolderId,
            HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        return ResponseEntity.status(403).body(Map.of("error", "部门管理员无权访问员工个人文件夹"));
    }

    @Deprecated
    @GetMapping("/employees/{userId}/personal-files")
    public ResponseEntity<?> getEmployeePersonalFiles(
            @PathVariable Integer userId,
            @RequestParam(required = false) Integer folderId,
            HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        return ResponseEntity.status(403).body(Map.of("error", "部门管理员无权访问员工个人文件夹"));
    }

    @Deprecated
    @GetMapping("/employees/{userId}/personal-files/{fileId}")
    public ResponseEntity<?> getEmployeePersonalFile(
            @PathVariable Integer userId,
            @PathVariable Integer fileId,
            HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        return ResponseEntity.status(403).body(Map.of("error", "部门管理员无权访问员工个人文件夹"));
    }

    @Deprecated
    @GetMapping(value = "/employees/{userId}/personal-files/{fileId}/content", produces = "text/plain; charset=UTF-8")
    public ResponseEntity<String> getEmployeePersonalFileContent(
            @PathVariable Integer userId,
            @PathVariable Integer fileId,
            HttpSession session) throws IOException {
        if (!isDeptAdmin(session)) return ResponseEntity.status(403).build();
        return ResponseEntity.status(403).build();
    }

    @Deprecated
    @PutMapping("/employees/{userId}/personal-files/{fileId}/content")
    public ResponseEntity<?> saveEmployeePersonalFileContent(
            @PathVariable Integer userId,
            @PathVariable Integer fileId,
            @RequestBody Map<String, Object> body,
            HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        return ResponseEntity.status(403).body(Map.of("error", "部门管理员无权访问员工个人文件夹"));
    }

    // ========================
    // 转换辅助方法
    // ========================

    private Map<String, Object> toUserMap(User user) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", user.getId());
        map.put("username", user.getUsername());
        map.put("realName", user.getRealName());
        map.put("role", user.getRole() != null ? user.getRole().name() : null);
        map.put("isLocked", user.getIsLocked());
        map.put("lastLoginTime", user.getLastLoginTime());
        map.put("lastLoginIp", user.getLastLoginIp());
        map.put("createdAt", user.getCreatedAt());

        // 获取部门名称
        if (user.getDepartmentId() != null) {
            departmentRepository.findById(user.getDepartmentId())
                    .ifPresent(dept -> map.put("departmentName", dept.getName()));
        }
        return map;
    }

    private Map<String, Object> toFolderMap(Folder folder) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", folder.getId());
        map.put("name", folder.getName());
        map.put("parentFolderId", folder.getParentFolderId());
        map.put("departmentId", folder.getDepartmentId());
        map.put("requiresUploadApproval", folder.getRequiresUploadApproval());
        map.put("watermarkEnabled", folder.getWatermarkEnabled());
        map.put("watermarkText", folder.getWatermarkText());
        map.put("createdAt", folder.getCreatedAt());
        map.put("updatedAt", folder.getUpdatedAt());
        return map;
    }

    private Map<String, Object> toFileMap(File file) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", file.getId());
        map.put("name", file.getName());
        map.put("folderId", file.getFolderId());
        map.put("uploadUserId", file.getUploadUserId());
        map.put("fileSize", file.getFileSize());
        map.put("mimeType", file.getMimeType());
        map.put("currentVersionId", file.getCurrentVersionId());
        map.put("watermarkEnabled", file.getWatermarkEnabled());
        map.put("createdAt", file.getCreatedAt());
        map.put("updatedAt", file.getUpdatedAt());

        // 获取上传人姓名
        if (file.getUploadUserId() != null) {
            userRepository.findById(file.getUploadUserId())
                    .ifPresent(u -> map.put("uploadUserName", u.getRealName()));
        }

        return map;
    }

    private Map<String, Object> toVersionMap(FileVersion version) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", version.getId());
        map.put("fileId", version.getFileId());
        map.put("versionNumber", version.getVersionNumber());
        map.put("fileSize", version.getFileSize());
        map.put("uploadedBy", version.getUploadedBy());
        map.put("uploadTime", version.getUploadTime());
        map.put("changeDesc", version.getChangeDesc());

        if (version.getUploadedBy() != null) {
            userRepository.findById(version.getUploadedBy())
                    .ifPresent(u -> map.put("uploadedByName", u.getRealName()));
        }
        return map;
    }

    private Map<String, Object> toRecycleBinMap(RecycleBin record) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", record.getId());
        map.put("resourceType", record.getResourceType() != null ? record.getResourceType().name() : null);
        map.put("resourceId", record.getResourceId());
        map.put("originalPath", record.getOriginalPath());
        map.put("deletedBy", record.getDeletedBy());
        map.put("deletedTime", record.getDeletedTime());

        if (record.getDeletedBy() != null) {
            userRepository.findById(record.getDeletedBy())
                    .ifPresent(u -> map.put("deleterName", u.getRealName()));
        }
        return map;
    }

    private Map<String, Object> toShareMap(Share share) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", share.getId());
        map.put("shareToken", share.getShareToken());
        map.put("resourceType", share.getResourceType() != null ? share.getResourceType().name() : null);
        map.put("resourceId", share.getResourceId());
        map.put("createdBy", share.getCreatedBy());
        map.put("targetType", share.getTargetType() != null ? share.getTargetType().name() : null);
        map.put("targetId", share.getTargetId());
        map.put("expireTime", share.getExpireTime());
        map.put("isActive", share.getIsActive());
        map.put("hasPassword", share.getSharePassword() != null && !share.getSharePassword().isEmpty());
        map.put("remark", share.getRemark());
        map.put("createdAt", share.getCreatedAt());

        boolean expired = share.getExpireTime() != null && share.getExpireTime().isBefore(LocalDateTime.now());
        map.put("expired", expired);

        if (share.getResourceType() == Share.ResourceType.file) {
            fileRepository.findById(share.getResourceId())
                    .ifPresent(f -> map.put("resourceName", f.getName()));
        } else if (share.getResourceType() == Share.ResourceType.folder) {
            folderRepository.findById(share.getResourceId())
                    .ifPresent(f -> map.put("resourceName", f.getName()));
        }

        if (share.getCreatedBy() != null) {
            userRepository.findById(share.getCreatedBy())
                    .ifPresent(u -> map.put("creatorName", u.getRealName()));
        }

        return map;
    }

    private boolean isTextEditable(String mimeType, String fileName) {
        if (mimeType == null && fileName == null) return false;
        String name = (fileName != null ? fileName : "").toLowerCase();
        String type = mimeType != null ? mimeType.toLowerCase() : "";

        if (type.equals("text/plain") || type.equals("text/html") || type.equals("text/css") ||
            type.equals("text/javascript") || type.equals("application/json") ||
            type.equals("application/xml") || type.equals("text/xml") ||
            type.equals("image/svg+xml")) {
            return true;
        }
        if (name.endsWith(".txt") || name.endsWith(".md") || name.endsWith(".java") ||
            name.endsWith(".js") || name.endsWith(".ts") || name.endsWith(".py") ||
            name.endsWith(".html") || name.endsWith(".css") || name.endsWith(".xml") ||
            name.endsWith(".json") || name.endsWith(".sql") || name.endsWith(".sh") ||
            name.endsWith(".bat") || name.endsWith(".yml") || name.endsWith(".yaml") ||
            name.endsWith(".properties") || name.endsWith(".log")) {
            return true;
        }
        if (name.endsWith(".doc") || name.endsWith(".docx")) {
            return true;
        }
        return false;
    }

    private String urlencode(String value) {
        try {
            return URLEncoder.encode(value, StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        } catch (Exception e) {
            return value;
        }
    }
}
