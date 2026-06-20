package com.example.enterprisedocumentstorageandsharingplatform.controller;

import com.example.enterprisedocumentstorageandsharingplatform.entity.File;
import com.example.enterprisedocumentstorageandsharingplatform.entity.FileVersion;
import com.example.enterprisedocumentstorageandsharingplatform.entity.User;
import com.example.enterprisedocumentstorageandsharingplatform.repository.UserRepository;
import com.example.enterprisedocumentstorageandsharingplatform.service.AIService;
import com.example.enterprisedocumentstorageandsharingplatform.service.FileAccessService;
import com.example.enterprisedocumentstorageandsharingplatform.service.FileService;
import com.example.enterprisedocumentstorageandsharingplatform.service.FileVersionService;
import com.example.enterprisedocumentstorageandsharingplatform.service.OperationLogService;
import com.example.enterprisedocumentstorageandsharingplatform.service.WatermarkService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/files")
@RequiredArgsConstructor
public class FileController {

    private final FileService fileService;
    private final FileVersionService fileVersionService;
    private final OperationLogService operationLogService;
    private final WatermarkService watermarkService;
    private final UserRepository userRepository;
    private final FileAccessService fileAccessService;
    private final AIService aiService;

    @Value("${app.storage.path:./storage}")
    private String storagePath;

    @GetMapping("/folder/{folderId}")
    public ResponseEntity<List<File>> listByFolder(@PathVariable Integer folderId) {
        return ResponseEntity.ok(fileService.getFilesByFolder(folderId));
    }

    // 获取指定文件夹下的所有文件
    @GetMapping("/folder/{folderId}/all")
    public ResponseEntity<List<File>> listAllByFolder(@PathVariable Integer folderId) {
        return ResponseEntity.ok(fileService.getAllFilesByFolder(folderId));
    }

    // 按文件夹ID获取文件（支持 null/0 表示根目录）
    @GetMapping("/by-folder")
    public ResponseEntity<List<File>> listByFolderId(@RequestParam(required = false) Integer folderId) {
        return ResponseEntity.ok(fileService.getFilesByFolderId(folderId));
    }

    // 按文件夹ID获取我的文件
    @GetMapping("/mine/by-folder")
    public ResponseEntity<List<File>> listMineByFolderId(@RequestParam Integer userId, @RequestParam(required = false) Integer folderId) {
        List<File> files = fileService.getMyFiles(userId);
        if (folderId == null || folderId == 0) {
            // 根目录：过滤出不在任何文件夹或 folderId=0 的文件
            return ResponseEntity.ok(files.stream().filter(f -> f.getFolderId() == null || f.getFolderId() == 0).toList());
        }
        return ResponseEntity.ok(files.stream().filter(f -> folderId.equals(f.getFolderId())).toList());
    }

    @GetMapping("/mine")
    public ResponseEntity<List<File>> listMine(@RequestParam Integer userId) {
        return ResponseEntity.ok(fileService.getMyFiles(userId));
    }

    // 获取所有文件（超级管理员使用）
    @GetMapping("/all")
    public ResponseEntity<List<File>> listAll() {
        return ResponseEntity.ok(fileService.getAllFiles());
    }

    @GetMapping("/{id}")
    public ResponseEntity<File> get(@PathVariable Integer id) {
        return ResponseEntity.ok(fileService.getFile(id));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam("folderId") Integer folderId,
            @RequestParam("userId") Integer userId
    ) throws IOException {
        System.out.println("[UPLOAD] userId=" + userId + " folderId=" + folderId + " file=" + file.getOriginalFilename());
        FileService.UploadResult result = fileService.upload(file, folderId, userId);
        System.out.println("[UPLOAD] result: " + result);
        // 统一向前端返回：fileId / approvalId / requiresApproval / message
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    @PutMapping(value = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<File> edit(
            @PathVariable Integer id,
            @RequestParam("file") MultipartFile file,
            @RequestParam("userId") Integer userId,
            @RequestParam(value = "changeDesc", required = false) String changeDesc
    ) throws IOException {
        return ResponseEntity.ok(fileService.edit(id, file, userId, changeDesc));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Integer id,
                                       HttpServletRequest request) {
        Integer sessionUserId = getCurrentUserId(request);
        if (sessionUserId == null || sessionUserId <= 0) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        fileService.delete(id, sessionUserId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/rename")
    public ResponseEntity<File> rename(@PathVariable Integer id, @Valid @RequestBody RenameFileRequest request) {
        return ResponseEntity.ok(fileService.rename(id, request.getName()));
    }

    @Data
    public static class RenameFileRequest {
        @NotBlank(message = "文件名称不能为空")
        private String name;
    }

    @GetMapping("/{id}/info")
    public ResponseEntity<Map<String, Object>> fileInfo(@PathVariable Integer id) throws IOException {
        File file = fileService.getFile(id);
        String mimeType = file.getMimeType();
        boolean previewable = isPreviewable(mimeType);

        Map<String, Object> info = new java.util.HashMap<>();
        info.put("name", file.getName());
        info.put("mimeType", mimeType);
        info.put("previewable", previewable);
        info.put("size", file.getFileSize());

        return ResponseEntity.ok(info);
    }

    @GetMapping(value = "/{id}/preview", produces = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<?> preview(@PathVariable Integer id,
            @RequestParam(required = false) Integer userId,
            HttpServletRequest request) {
        try {
            File file = fileService.getFile(id);
            operationLogService.logSuccess(userId, OperationLogService.TYPE_FILE_PREVIEW,
                    "FILE", id, "预览文件: " + file.getName(), request);
            String mimeType = file.getMimeType();
            String name = file.getName().toLowerCase();

            // 构造水印文本
            String watermarkText = buildWatermarkText(userId, file);

            // Word 文档需要提取文本内容
            if (isWordDocument(mimeType, name)) {
                String text = fileService.extractWordText(id, watermarkText);
                return ResponseEntity.ok()
                        .contentType(MediaType.TEXT_HTML)
                        .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                        .body(text.getBytes(StandardCharsets.UTF_8));
            }

            // Excel 文档需要提取表格内容
            if (isExcelDocument(mimeType, name)) {
                String html = fileService.extractExcelText(id, watermarkText);
                return ResponseEntity.ok()
                        .contentType(MediaType.TEXT_HTML)
                        .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                        .body(html.getBytes(StandardCharsets.UTF_8));
            }

            // 原生支持的类型（图片、PDF、文本等）
            byte[] bytes = fileService.preview(id);

            // 水印（图片 + PDF）
            if (mimeType != null) {
                if (mimeType.startsWith("image/")) {
                    try {
                        bytes = watermarkService.overlayImage(bytes, watermarkText);
                    } catch (Exception e) {
                        // 失败不阻塞
                    }
                } else if (mimeType.equals("application/pdf")) {
                    bytes = watermarkService.overlayPdf(bytes, watermarkText);
                }
            }

            MediaType mediaType = parseMediaType(mimeType);
            return ResponseEntity.ok()
                    .contentType(mediaType)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename*=UTF-8''" + urlencode(file.getName()))
                    .body(new ByteArrayResource(bytes));
        } catch (IOException e) {
            String msg = e.getMessage();
            if (msg != null && (msg.contains("解密失败") || msg.contains("Tag mismatch") ||
                    msg.contains("BadPaddingException") || msg.contains("文件不存在"))) {
                return ResponseEntity.status(500)
                        .body(Map.of("error", "预览失败：" + msg));
            }
            return ResponseEntity.status(500)
                    .body(Map.of("error", msg != null ? msg : "预览失败"));
        } catch (Exception e) {
            return ResponseEntity.status(500)
                    .body(Map.of("error", e.getMessage() != null ? e.getMessage() : "预览失败"));
        }
    }

    private String buildWatermarkText(Integer userId, File file) {
        String user = "guest";
        if (userId != null) {
            user = userRepository.findById(userId)
                    .map(u -> u.getRealName() != null ? u.getRealName() : u.getUsername())
                    .orElse("user-" + userId);
        }
        return user + " · " + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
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

    private String watermarkedFileName(String originalName) {
        if (originalName == null || !originalName.contains(".")) return "watermarked.html";
        int idx = originalName.lastIndexOf('.');
        return originalName.substring(0, idx) + "_watermarked" + originalName.substring(idx) + ".html";
    }

    private MediaType parseMediaType(String mimeType) {
        if (mimeType == null) return MediaType.APPLICATION_OCTET_STREAM;
        try {
            return MediaType.parseMediaType(mimeType);
        } catch (Exception e) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }

    @GetMapping(value = "/{id}/download", produces = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<ByteArrayResource> download(@PathVariable Integer id,
            @RequestParam(required = false) Integer userId,
            HttpServletRequest request) throws IOException {
        File file = fileService.getFile(id);
        String mimeType = file.getMimeType();
        String name = file.getName().toLowerCase();
        String watermarkText = buildWatermarkText(userId, file);
        byte[] bytes;

        if (isWordDocument(mimeType, name)) {
            bytes = fileService.extractWordText(id, watermarkText).getBytes(StandardCharsets.UTF_8);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + urlencode(watermarkedFileName(file.getName())))
                    .contentType(MediaType.TEXT_HTML)
                    .body(new ByteArrayResource(bytes));
        }

        if (isExcelDocument(mimeType, name)) {
            bytes = fileService.extractExcelText(id, watermarkText).getBytes(StandardCharsets.UTF_8);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + urlencode(watermarkedFileName(file.getName())))
                    .contentType(MediaType.TEXT_HTML)
                    .body(new ByteArrayResource(bytes));
        }

        bytes = fileService.download(id);

        if (mimeType != null) {
            if (mimeType.startsWith("image/")) {
                try {
                    bytes = watermarkService.overlayImage(bytes, watermarkText);
                } catch (Exception e) {
                    // failed watermark should not block download
                }
            } else if (mimeType.equals("application/pdf")) {
                try {
                    bytes = watermarkService.overlayPdf(bytes, watermarkText);
                } catch (Exception e) {
                    // failed watermark should not block download
                }
            }
        }

        operationLogService.logSuccess(userId, OperationLogService.TYPE_FILE_DOWNLOAD,
                "FILE", id, "下载文件: " + file.getName(), request);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + urlencode(file.getName()))
                .body(new ByteArrayResource(bytes));
    }

    @GetMapping("/{id}/versions")
    public ResponseEntity<?> versions(@PathVariable Integer id, HttpServletRequest request) {
        File file = fileService.getFile(id);
        Integer userId = getCurrentUserId(request);
        if (!fileAccessService.canView(userId, file)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "无权查看该文件版本"));
        }
        return ResponseEntity.ok(fileVersionService.findByFileId(id));
    }

    // 获取文件文本内容用于编辑
    @GetMapping(value = "/{id}/content", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> getContent(@PathVariable Integer id) throws IOException {
        String content = fileService.getFileContent(id);
        return ResponseEntity.ok(content);
    }

    // 保存编辑后的文件内容
    @PutMapping("/{id}/content")
    public ResponseEntity<?> saveContent(
            @PathVariable Integer id,
            @RequestParam("content") String content,
            @RequestParam("userId") Integer userId
    ) {
        try {
            File file = fileService.saveFileContent(id, content, userId);
            return ResponseEntity.ok(file);
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    // 判断文件是否可编辑
    @GetMapping("/{id}/editable")
    public ResponseEntity<Map<String, Boolean>> isEditable(@PathVariable Integer id) {
        File file = fileService.getFile(id);
        boolean editable = fileService.isEditable(file.getMimeType(), file.getName());
        return ResponseEntity.ok(Map.of("editable", editable));
    }

    // 回滚到指定版本
    @PostMapping("/{fileId}/versions/{versionId}/rollback")
    public ResponseEntity<?> rollbackToVersion(
            @PathVariable Integer fileId,
            @PathVariable Integer versionId,
            HttpServletRequest request
    ) {
        File file = fileService.getFile(fileId);
        Integer userId = getCurrentUserId(request);
        if (!fileAccessService.canEdit(userId, file)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "无权回滚该文件版本"));
        }
        try {
            File updated = fileService.rollbackToVersion(fileId, versionId);
            return ResponseEntity.ok(updated);
        } catch (IllegalArgumentException | java.io.FileNotFoundException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (IOException e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", "版本回滚失败"));
        }
    }

    // AI 文档总结（通义千问）
    @GetMapping("/{id}/ai-summary")
    public ResponseEntity<?> aiSummary(
            @PathVariable Integer id,
            @RequestParam(required = false) Integer userId,
            HttpServletRequest request) {
        try {
            if (userId == null) {
                userId = getCurrentUserId(request);
            }
            File file = fileService.getFile(id);
            if (file == null) {
                return ResponseEntity.status(404).body(Map.of("error", "文件不存在"));
            }
            // 获取文件文本内容（解密后提取纯文本）
            String content;
            try {
                content = fileService.getFileContent(id);
            } catch (IOException e) {
                String msg = e.getMessage();
                if (msg != null && (msg.contains("解密失败") || msg.contains("Tag mismatch") || msg.contains("BadPaddingException"))) {
                    return ResponseEntity.status(500).body(Map.of(
                            "error", "文件解密失败，可能是文件加密密钥不一致（请检查配置文件中的加密密码是否未更改）\n原始错误：" + msg
                    ));
                }
                return ResponseEntity.status(500).body(Map.of("error", msg != null ? msg : "读取文件内容失败"));
            }
            if (content == null || content.trim().isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "文件内容为空，无法生成摘要"));
            }
            AIService.SummaryResult result = aiService.summarize(content);
            return ResponseEntity.ok(Map.of(
                    "summary", result.getSummary(),
                    "keywords", result.getKeywords()
            ));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return ResponseEntity.status(500).body(Map.of("error", "请求被中断"));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "AI 服务异常：" + e.getMessage()));
        }
    }

    // 全局文件搜索
    @GetMapping("/search")
    public ResponseEntity<List<File>> search(
            @RequestParam String keyword,
            @RequestParam(required = false) Integer folderId,
            @RequestParam(required = false) Integer userId
    ) {
        List<File> results;
        if (userId != null) {
            results = fileService.searchFilesByUser(keyword, userId);
        } else if (folderId != null && folderId != 0) {
            results = fileService.searchFilesInFolder(keyword, folderId);
        } else {
            results = fileService.searchFiles(keyword);
        }
        return ResponseEntity.ok(results);
    }

    private String urlencode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replaceAll("\\+", "%20");
    }

    private Integer getCurrentUserId(HttpServletRequest request) {
        if (request == null) return null;
        Object userId = request.getSession().getAttribute("userId");
        if (userId instanceof Integer) return (Integer) userId;
        if (userId instanceof Long) return ((Long) userId).intValue();
        return null;
    }

}
