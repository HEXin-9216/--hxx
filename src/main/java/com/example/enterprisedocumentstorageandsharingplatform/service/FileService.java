package com.example.enterprisedocumentstorageandsharingplatform.service;

import com.example.enterprisedocumentstorageandsharingplatform.entity.File;
import com.example.enterprisedocumentstorageandsharingplatform.entity.FileVersion;
import com.example.enterprisedocumentstorageandsharingplatform.entity.Folder;
import com.example.enterprisedocumentstorageandsharingplatform.entity.UploadApproval;
import com.example.enterprisedocumentstorageandsharingplatform.entity.User;
import com.example.enterprisedocumentstorageandsharingplatform.repository.FileRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.FolderRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.UploadApprovalRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class FileService {

    private final FileRepository fileRepository;
    private final FileVersionService fileVersionService;
    private final RecycleBinService recycleBinService;
    private final OperationLogService operationLogService;
    private final FolderRepository folderRepository;
    private final UploadApprovalRepository uploadApprovalRepository;
    private final UserRepository userRepository;
    private final EncryptionService encryptionService;

    @Value("${app.storage.path:./storage}")
    private String storagePath;

    @Transactional(readOnly = true)
    public List<File> getFilesByFolder(Integer folderId) {
        return fileRepository.findByFolderIdAndIsDeletedFalse(folderId);
    }

    // 获取指定文件夹下的所有未删除文件
    @Transactional(readOnly = true)
    public List<File> getAllFilesByFolder(Integer folderId) {
        return fileRepository.findByFolderIdAndIsDeletedFalse(folderId);
    }

    // 获取指定文件夹ID的文件（支持 null/0 表示根目录）
    @Transactional(readOnly = true)
    public List<File> getFilesByFolderId(Integer folderId) {
        if (folderId == null || folderId == 0) {
            // 根目录：获取所有文件夹ID为null或0的文件
            return fileRepository.findRootFiles();
        }
        return fileRepository.findByFolderIdAndIsDeletedFalse(folderId);
    }

    @Transactional(readOnly = true)
    public List<File> getMyFiles(Integer userId) {
        return fileRepository.findByUploadUserIdAndIsDeletedFalse(userId);
    }

    @Transactional(readOnly = true)
    public List<File> getAllFiles() {
        return fileRepository.findAllActive();
    }

    @Transactional(readOnly = true)
    public List<File> getRootFiles() {
        return fileRepository.findRootFiles();
    }

    // 全局文件搜索（按文件名模糊匹配）
    @Transactional(readOnly = true)
    public List<File> searchFiles(String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) {
            return List.of();
        }
        return fileRepository.searchByName(keyword.trim());
    }

    // 在指定文件夹下搜索文件
    @Transactional(readOnly = true)
    public List<File> searchFilesInFolder(String keyword, Integer folderId) {
        if (keyword == null || keyword.trim().isEmpty()) {
            return List.of();
        }
        if (folderId == null || folderId == 0) {
            return searchFiles(keyword);
        }
        return fileRepository.searchByNameAndFolder(keyword.trim(), folderId);
    }

    // 按用户ID搜索文件
    @Transactional(readOnly = true)
    public List<File> searchFilesByUser(String keyword, Integer userId) {
        if (keyword == null || keyword.trim().isEmpty()) {
            return List.of();
        }
        return fileRepository.searchByNameAndUser(keyword.trim(), userId);
    }

    @Transactional(readOnly = true)
    public File getFile(Integer id) {
        return fileRepository.findById(id)
                .orElseThrow(() -> new IllegalStateException("文件不存在"));
    }


    @Transactional
    public UploadResult upload(MultipartFile multipart, Integer folderId, Integer userId) throws IOException {
        System.out.println("[FileService.upload] START - userId=" + userId + " folderId=" + folderId + " file=" + multipart.getOriginalFilename());
        // 0) 如果未指定文件夹，自动使用用户个人根文件夹
        if (folderId == null || folderId <= 0) {
            User user = userRepository.findById(userId).orElse(null);
            if (user != null && user.getPersonalRootFolderId() != null) {
                folderId = user.getPersonalRootFolderId();
            } else {
                return new UploadResult(null, null, false, "无法获取个人根文件夹，请联系管理员");
            }
        }

        // 1) 判断目标文件夹是否需要审批
        boolean requiresApproval = false;
        if (folderId != null && folderId > 0) {
            requiresApproval = folderRepository.findById(folderId)
                    .map(Folder::getRequiresUploadApproval)
                    .orElse(false);
        }
        System.out.println("[FileService.upload] folderId=" + folderId + " requiresApproval=" + requiresApproval);

        String originalFilename = multipart.getOriginalFilename();
        String ext = "";
        if (originalFilename != null && originalFilename.contains(".")) {
            ext = originalFilename.substring(originalFilename.lastIndexOf("."));
        }

        if (requiresApproval) {
            // === 需审批：落到 pending 暂存区 + 建 UploadApproval 记录 ===
            Path tempDir = Paths.get(storagePath, "pending", String.valueOf(userId));
            Files.createDirectories(tempDir);

            // 获取或创建该存储路径的盐值
            byte[] salt = encryptionService.getOrCreateSalt(tempDir);

            // 读取文件内容
            byte[] fileBytes = multipart.getBytes();

            // 加密文件内容
            byte[] encryptedBytes;
            try {
                encryptedBytes = encryptionService.encrypt(fileBytes, salt);
            } catch (Exception e) {
                throw new IOException("文件加密失败: " + e.getMessage(), e);
            }

            String storedName = UUID.randomUUID() + ext;
            Path tempPath = tempDir.resolve(storedName);

            // 写入加密后的文件内容
            Files.write(tempPath, encryptedBytes);

            UploadApproval approval = new UploadApproval();
            approval.setApplicantId(userId);
            approval.setFolderId(folderId);
            approval.setFileName(originalFilename);
            approval.setFileSize(multipart.getSize());
            approval.setTempStoragePath(tempPath.toString());
            approval.setStatus(UploadApproval.Status.pending);
            UploadApproval saved = uploadApprovalRepository.save(approval);

            tryLog(() -> operationLogService.logSuccess(userId, "UPLOAD_APPLY",
                    "UPLOAD_APPROVAL", saved.getId(),
                    "提交上传申请: " + originalFilename + " (待审批)",
                    getCurrentRequest()));

            return new UploadResult(null, saved.getId(), true, "文件已提交审批，待部门管理员审核后生效");
        } else {
            // === 正常上传：直接落库 ===
            Path uploadDir = Paths.get(storagePath, "files", String.valueOf(folderId));
            Files.createDirectories(uploadDir);

            // 获取或创建该存储路径的盐值
            byte[] salt = encryptionService.getOrCreateSalt(uploadDir);

            // 读取文件内容
            byte[] fileBytes = multipart.getBytes();

            // 加密文件内容
            byte[] encryptedBytes;
            try {
                encryptedBytes = encryptionService.encrypt(fileBytes, salt);
            } catch (Exception e) {
                throw new IOException("文件加密失败: " + e.getMessage(), e);
            }

            String storedName = UUID.randomUUID() + ext;
            Path target = uploadDir.resolve(storedName);

            // 写入加密后的文件内容
            Files.write(target, encryptedBytes);

            File file = new File();
            file.setName(originalFilename);
            file.setFolderId(folderId);
            file.setUploadUserId(userId);
            file.setFileSize(multipart.getSize());
            file.setStoragePath(target.toString());
            file.setMimeType(multipart.getContentType());
            file.setWatermarkEnabled(false);
            file.setIsDeleted(false);

            File saved = fileRepository.save(file);

            FileVersion version = new FileVersion();
            version.setFileId(saved.getId());
            version.setVersionNumber(1);
            version.setStoragePath(saved.getStoragePath());
            version.setFileSize(saved.getFileSize());
            version.setUploadedBy(userId);
            fileVersionService.save(version);

            saved.setCurrentVersionId(version.getId());
            fileRepository.save(saved);

            tryLog(() -> operationLogService.logSuccess(userId, OperationLogService.TYPE_FILE_UPLOAD,
                    "FILE", saved.getId(),
                    "上传文件: " + originalFilename + " (大小: " + formatSize(multipart.getSize()) + ")",
                    getCurrentRequest()));

            return new UploadResult(saved.getId(), null, false, "上传成功");
        }
    }

    /**
     * 上传结果：成功/待审批 二选一
     */
    @lombok.Data
    @lombok.AllArgsConstructor
    public static class UploadResult {
        /** 直接生效的 fileId（requiresApproval=false 时） */
        private Integer fileId;
        /** 审批单的 approvalId（requiresApproval=true 时） */
        private Integer approvalId;
        /** 是否需要审批 */
        private boolean requiresApproval;
        /** 前端消息 */
        private String message;
    }

    @Transactional
    public File rename(Integer id, String name) {
        File file = getFile(id);
        String oldName = file.getName();
        file.setName(name);
        file.setUpdatedAt(LocalDateTime.now());
        File saved = fileRepository.save(file);
        tryLog(() -> operationLogService.logSuccess(file.getUploadUserId(), OperationLogService.TYPE_FILE_RENAME,
                "FILE", id, "重命名文件: " + oldName + " -> " + name, getCurrentRequest()));
        return saved;
    }

    @Transactional
    public File rollbackToVersion(Integer fileId, Integer versionId) throws IOException {
        File file = getFile(fileId);
        FileVersion targetVersion = fileVersionService.getVersion(versionId);

        if (!targetVersion.getFileId().equals(fileId)) {
            throw new IllegalArgumentException("版本不属于该文件");
        }

        // 读取旧版本文件内容
        Path oldPath = Paths.get(targetVersion.getStoragePath());
        if (!Files.exists(oldPath)) {
            throw new FileNotFoundException("版本文件不存在");
        }

        byte[] oldFileBytes = Files.readAllBytes(oldPath);

        // 解密旧版本文件内容
        Path oldStorageDir = oldPath.getParent();
        byte[] salt = encryptionService.getOrCreateSalt(oldStorageDir);
        byte[] decryptedBytes;
        try {
            decryptedBytes = encryptionService.decrypt(oldFileBytes, salt);
        } catch (Exception e) {
            throw new IOException("版本文件解密失败: " + e.getMessage(), e);
        }

        // 创建新版本（当前版本变为历史）
        String fileName = file.getName();
        String ext = "";
        if (fileName.contains(".")) {
            ext = fileName.substring(fileName.lastIndexOf("."));
        }
        String storedName = UUID.randomUUID() + ext;

        Path uploadDir = Paths.get(storagePath, "files", String.valueOf(file.getFolderId()));
        Files.createDirectories(uploadDir);
        Path newPath = uploadDir.resolve(storedName);

        // 加密后写入
        byte[] newSalt = encryptionService.getOrCreateSalt(uploadDir);
        byte[] newEncryptedBytes;
        try {
            newEncryptedBytes = encryptionService.encrypt(decryptedBytes, newSalt);
        } catch (Exception e) {
            throw new IOException("版本文件加密失败: " + e.getMessage(), e);
        }
        Files.write(newPath, newEncryptedBytes);

        // 保存新版本记录
        FileVersion newVersion = new FileVersion();
        newVersion.setFileId(fileId);
        newVersion.setVersionNumber((int) fileVersionService.countByFileId(fileId) + 1);
        newVersion.setStoragePath(newPath.toString());
        newVersion.setFileSize(targetVersion.getFileSize());
        newVersion.setUploadedBy(null); // 回滚操作不记录上传者
        newVersion.setChangeDesc("回滚到版本 " + targetVersion.getVersionNumber());
        FileVersion savedVersion = fileVersionService.save(newVersion);

        // 更新文件信息
        file.setStoragePath(newPath.toString());
        file.setFileSize(targetVersion.getFileSize());
        file.setCurrentVersionId(savedVersion.getId());
        file.setUpdatedAt(LocalDateTime.now());
        return fileRepository.save(file);
    }

    @Transactional
    public File edit(Integer id, MultipartFile multipart, Integer userId, String changeDesc) throws IOException {
        File file = getFile(id);

        Path oldPath = Paths.get(file.getStoragePath());
        if (!Files.exists(oldPath)) {
            throw new FileNotFoundException("原文件不存在，无法编辑");
        }

        // 读取并解密原文件
        Path oldStorageDir = oldPath.getParent();
        byte[] oldSalt = encryptionService.getOrCreateSalt(oldStorageDir);
        byte[] oldFileBytes = Files.readAllBytes(oldPath);
        byte[] decryptedBytes;
        try {
            decryptedBytes = encryptionService.decrypt(oldFileBytes, oldSalt);
        } catch (Exception e) {
            throw new IOException("原文件解密失败: " + e.getMessage(), e);
        }

        String originalFilename = multipart.getOriginalFilename();
        String ext = "";
        if (originalFilename != null && originalFilename.contains(".")) {
            ext = originalFilename.substring(originalFilename.lastIndexOf("."));
        }
        String storedName = UUID.randomUUID() + ext;

        Path uploadDir = Paths.get(storagePath, "files", String.valueOf(file.getFolderId()));
        Files.createDirectories(uploadDir);
        Path newPath = uploadDir.resolve(storedName);

        // 读取新文件内容并加密
        byte[] newFileBytes = multipart.getBytes();
        byte[] newSalt = encryptionService.getOrCreateSalt(uploadDir);
        byte[] newEncryptedBytes;
        try {
            newEncryptedBytes = encryptionService.encrypt(newFileBytes, newSalt);
        } catch (Exception e) {
            throw new IOException("新文件加密失败: " + e.getMessage(), e);
        }
        Files.write(newPath, newEncryptedBytes);

        FileVersion version = new FileVersion();
        version.setFileId(file.getId());
        version.setVersionNumber((int) fileVersionService.countByFileId(file.getId()) + 1);
        version.setStoragePath(newPath.toString());
        version.setFileSize(multipart.getSize());
        version.setUploadedBy(userId);
        fileVersionService.save(version);

        file.setCurrentVersionId(version.getId());
        file.setFileSize(multipart.getSize());
        file.setStoragePath(newPath.toString());
        file.setUpdatedAt(LocalDateTime.now());

        return fileRepository.save(file);
    }

    @Transactional
    public void delete(Integer id, Integer deletedBy) {
        File file = getFile(id);
        String fileName = file.getName();
        if (recycleBinService != null) {
            recycleBinService.addFileToRecycleBin(id, deletedBy);
        }
        file.setIsDeleted(true);
        file.setUpdatedAt(LocalDateTime.now());
        fileRepository.save(file);

        tryLog(() -> operationLogService.logSuccess(deletedBy, OperationLogService.TYPE_FILE_DELETE,
                "FILE", id, "删除文件: " + fileName, getCurrentRequest()));

        try {
            Path path = Paths.get(file.getStoragePath());
            if (Files.exists(path)) {
                Files.delete(path);
            }
        } catch (IOException e) {
            throw new IllegalStateException("文件删除失败：" + e.getMessage(), e);
        }
    }

    @Transactional(readOnly = true)
    public byte[] preview(Integer id) throws IOException {
        File file = getFile(id);
        Path path = Paths.get(file.getStoragePath());
        if (!Files.exists(path)) {
            throw new FileNotFoundException("预览文件不存在");
        }

        // 读取加密文件并解密
        byte[] encryptedBytes = Files.readAllBytes(path);
        Path storageDir = path.getParent();
        byte[] salt = encryptionService.getOrCreateSalt(storageDir);

        try {
            return encryptionService.decrypt(encryptedBytes, salt);
        } catch (Exception e) {
            throw new IOException("文件解密失败: " + e.getMessage(), e);
        }
    }

    public boolean isPreviewable(String mimeType, String name) {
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

    @Transactional(readOnly = true)
    public byte[] download(Integer id) throws IOException {
        File file = getFile(id);
        Path path = Paths.get(file.getStoragePath());
        if (!Files.exists(path)) {
            throw new FileNotFoundException("下载文件不存在");
        }

        // 读取加密文件并解密
        byte[] encryptedBytes = Files.readAllBytes(path);
        Path storageDir = path.getParent();
        byte[] salt = encryptionService.getOrCreateSalt(storageDir);

        try {
            return encryptionService.decrypt(encryptedBytes, salt);
        } catch (Exception e) {
            throw new IOException("文件解密失败: " + e.getMessage(), e);
        }
    }

    public String getStoragePath() {
        return storagePath;
    }

    public String extractWordText(Integer fileId, String watermarkText) throws IOException {
        File file = getFile(fileId);
        Path path = Paths.get(file.getStoragePath());
        String name = file.getName().toLowerCase();

        // 读取加密文件并解密
        byte[] encryptedBytes = Files.readAllBytes(path);
        Path storageDir = path.getParent();
        byte[] salt = encryptionService.getOrCreateSalt(storageDir);
        byte[] bytes;
        try {
            bytes = encryptionService.decrypt(encryptedBytes, salt);
        } catch (Exception e) {
            throw new IOException("文件解密失败: " + e.getMessage(), e);
        }

        StringBuilder text = new StringBuilder();
        text.append("<!DOCTYPE html><html><head><meta charset='UTF-8'><style>");
        text.append("body { font-family: '微软雅黑', 'Microsoft YaHei', Arial, sans-serif; padding: 20px; line-height: 1.8; background: #ffffff; color: #333333; margin: 0; position: relative; }");
        text.append("body::before { content: '").append(escapeHtml(watermarkText != null ? watermarkText : "")).append("'; position: fixed; top: 50%; left: 50%; transform: translate(-50%, -50%) rotate(-30deg); font-size: 24px; font-weight: bold; color: rgba(70,145,255,0.12); pointer-events: none; z-index: 9999; white-space: nowrap; }");
        text.append("h1 { font-size: 20px; font-weight: 600; border-bottom: 2px solid #e0e0e0; padding-bottom: 12px; margin-bottom: 20px; color: #1a1a1a; }");
        text.append("p { margin: 12px 0; color: #333333; }");
        text.append("</style></head><body>");
        text.append("<h1>").append(escapeHtml(file.getName())).append("</h1>");

        try {
            // 检测文件实际格式（通过文件头 magic bytes）
            // OLE2 Compound Document = Binary DOC (.doc)
            // PKZIP = OOXML (.docx)
            boolean isOle2Format = bytes.length >= 4 &&
                (bytes[0] & 0xFF) == 0xD0 && (bytes[1] & 0xFF) == 0xCF &&
                (bytes[2] & 0xFF) == 0x11 && (bytes[3] & 0xFF) == 0xE0;
            boolean isZipFormat = bytes.length >= 4 &&
                (bytes[0] & 0xFF) == 0x50 && (bytes[1] & 0xFF) == 0x4B;

            if (isOle2Format) {
                // 文件头是 OLE2 → Binary DOC 格式
                try {
                    HWPFDocument doc = new HWPFDocument(new ByteArrayInputStream(bytes));
                    WordExtractor extractor = new WordExtractor(doc);
                    for (String para : extractor.getParagraphText()) {
                        String trimmed = para.trim();
                        if (!trimmed.isEmpty()) {
                            text.append("<p>").append(escapeHtml(trimmed)).append("</p>");
                        }
                    }
                    extractor.close();
                    doc.close();
                } catch (Exception e) {
                    text.append("<p style='color: red;'>Word 文档解析失败（Binary DOC）</p>");
                    text.append("<p style='color: #666; font-size: 12px;'>").append(escapeHtml(e.getMessage())).append("</p>");
                }
            } else if (isZipFormat || name.endsWith(".docx")) {
                // 文件头是 ZIP 或扩展名为 .docx → OOXML 格式
                try {
                    XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(bytes));
                    for (XWPFParagraph p : doc.getParagraphs()) {
                        String paraText = p.getText();
                        if (paraText != null && !paraText.trim().isEmpty()) {
                            text.append("<p>").append(escapeHtml(paraText)).append("</p>");
                        }
                    }
                    doc.close();
                } catch (Exception e) {
                    text.append("<p style='color: red;'>Word 文档解析失败（OOXML）</p>");
                    text.append("<p style='color: #666; font-size: 12px;'>").append(escapeHtml(e.getMessage())).append("</p>");
                }
            } else {
                // 尝试按纯文本处理
                String content = new String(bytes, StandardCharsets.UTF_8);
                if (!content.trim().isEmpty()) {
                    text.append("<p>").append(escapeHtml(content)).append("</p>");
                } else {
                    text.append("<p style='color: red;'>无法识别的文档格式，或文件已损坏</p>");
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
            text.append("<p style='color: red;'>文档解析失败，无法提取内容</p>");
            text.append("<p style='color: #666; font-size: 12px;'>").append(escapeHtml(e.getClass().getName() + ": " + e.getMessage())).append("</p>");
        }

        text.append("</body></html>");
        return text.toString();
    }

    private String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                   .replace("<", "&lt;")
                   .replace(">", "&gt;")
                   .replace("\"", "&quot;")
                   .replace("\n", "<br>");
    }

    // 获取文件文本内容用于编辑
    @Transactional(readOnly = true)
    public String getFileContent(Integer fileId) throws IOException {
        File file = getFile(fileId);
        Path path = Paths.get(file.getStoragePath());
        String name = file.getName().toLowerCase();

        // 读取加密文件并解密
        byte[] encryptedBytes = Files.readAllBytes(path);
        Path storageDir = path.getParent();
        byte[] salt = encryptionService.getOrCreateSalt(storageDir);
        byte[] bytes;
        try {
            bytes = encryptionService.decrypt(encryptedBytes, salt);
        } catch (Exception e) {
            throw new IOException("文件解密失败: " + e.getMessage(), e);
        }

        // Word 文档返回提取的纯文本
        if (name.endsWith(".docx") || name.endsWith(".doc")) {
            return extractWordTextPlainFromBytes(fileId, bytes);
        }

        // 其他文件直接转为字符串
        return new String(bytes, StandardCharsets.UTF_8);
    }

    // 从字节数组提取 Word 文档纯文本（不重复读取文件）
    private String extractWordTextPlainFromBytes(Integer fileId, byte[] bytes) throws IOException {
        File file = getFile(fileId);
        String name = file.getName().toLowerCase();
        StringBuilder text = new StringBuilder();

        try {
            boolean isOle2Format = bytes.length >= 4 &&
                (bytes[0] & 0xFF) == 0xD0 && (bytes[1] & 0xFF) == 0xCF &&
                (bytes[2] & 0xFF) == 0x11 && (bytes[3] & 0xFF) == 0xE0;

            if (name.endsWith(".docx") && !isOle2Format) {
                XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(bytes));
                boolean first = true;
                for (XWPFParagraph p : doc.getParagraphs()) {
                    String paraText = p.getText();
                    if (paraText != null && !paraText.trim().isEmpty()) {
                        if (!first) text.append("\n");
                        text.append(paraText);
                        first = false;
                    }
                }
                doc.close();
            } else if (name.endsWith(".doc") || isOle2Format) {
                HWPFDocument doc = new HWPFDocument(new ByteArrayInputStream(bytes));
                WordExtractor extractor = new WordExtractor(doc);
                boolean first = true;
                for (String para : extractor.getParagraphText()) {
                    String trimmed = para.trim();
                    if (!trimmed.isEmpty()) {
                        if (!first) text.append("\n");
                        text.append(trimmed);
                        first = false;
                    }
                }
                extractor.close();
                doc.close();
            }
        } catch (Exception e) {
            return "文档解析失败: " + e.getMessage();
        }

        return text.toString();
    }

    // 保存编辑后的文件内容
    @Transactional
    public File saveFileContent(Integer fileId, String content, Integer userId) throws IOException {
        File file = getFile(fileId);
        Path uploadDir = Paths.get(storagePath, "files", String.valueOf(file.getFolderId()));
        Files.createDirectories(uploadDir);

        String storedName = UUID.randomUUID() + getExtension(file.getName());
        Path newPath = uploadDir.resolve(storedName);

        // 保存为 UTF-8 编码的文本文件并加密
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        byte[] salt = encryptionService.getOrCreateSalt(uploadDir);
        byte[] encryptedBytes;
        try {
            encryptedBytes = encryptionService.encrypt(bytes, salt);
        } catch (Exception e) {
            throw new IOException("文件加密失败: " + e.getMessage(), e);
        }
        Files.write(newPath, encryptedBytes);

        // 创建新版本
        FileVersion version = new FileVersion();
        version.setFileId(file.getId());
        version.setVersionNumber((int) fileVersionService.countByFileId(file.getId()) + 1);
        version.setStoragePath(newPath.toString());
        version.setFileSize((long) bytes.length);  // 使用原始内容大小
        version.setUploadedBy(userId);
        version.setChangeDesc("在线编辑保存");
        fileVersionService.save(version);

        // 更新文件信息
        file.setCurrentVersionId(version.getId());
        file.setFileSize((long) bytes.length);  // 使用原始内容大小
        file.setStoragePath(newPath.toString());
        file.setMimeType("text/plain"); // 编辑后转为纯文本
        file.setUpdatedAt(LocalDateTime.now());

        return fileRepository.save(file);
    }

    // 判断文件是否可编辑（文本类文件）
    public boolean isEditable(String mimeType, String fileName) {
        if (mimeType == null && fileName == null) return false;
        String name = (fileName != null ? fileName : "").toLowerCase();
        String type = mimeType != null ? mimeType.toLowerCase() : "";

        // 纯文本文件
        if (type.equals("text/plain") || type.equals("text/html") || type.equals("text/css") ||
            type.equals("text/javascript") || type.equals("application/json") ||
            type.equals("application/xml") || type.equals("text/xml") ||
            type.equals("image/svg+xml")) {
            return true;
        }
        // 常见代码文件
        if (name.endsWith(".txt") || name.endsWith(".md") || name.endsWith(".java") ||
            name.endsWith(".js") || name.endsWith(".ts") || name.endsWith(".py") ||
            name.endsWith(".html") || name.endsWith(".css") || name.endsWith(".xml") ||
            name.endsWith(".json") || name.endsWith(".sql") || name.endsWith(".sh") ||
            name.endsWith(".bat") || name.endsWith(".yml") || name.endsWith(".yaml") ||
            name.endsWith(".properties") || name.endsWith(".log")) {
            return true;
        }
        // Word 文档（提取文本后编辑）
        if (name.endsWith(".doc") || name.endsWith(".docx")) {
            return true;
        }
        return false;
    }

    private String getExtension(String filename) {
        if (filename == null || !filename.contains(".")) return "";
        return filename.substring(filename.lastIndexOf("."));
    }

    // 提取 Word 文档的纯文本（不带 HTML 标签）
    private String extractWordTextPlain(Integer fileId) throws IOException {
        File file = getFile(fileId);
        Path path = Paths.get(file.getStoragePath());
        String name = file.getName().toLowerCase();

        // 读取加密文件并解密
        byte[] encryptedBytes = Files.readAllBytes(path);
        Path storageDir = path.getParent();
        byte[] salt = encryptionService.getOrCreateSalt(storageDir);
        byte[] bytes;
        try {
            bytes = encryptionService.decrypt(encryptedBytes, salt);
        } catch (Exception e) {
            throw new IOException("文件解密失败: " + e.getMessage(), e);
        }
        StringBuilder text = new StringBuilder();

        try {
            // 检测文件实际格式（通过文件头 magic bytes）
            boolean isOle2Format = bytes.length >= 4 && 
                (bytes[0] & 0xFF) == 0xD0 && (bytes[1] & 0xFF) == 0xCF && 
                (bytes[2] & 0xFF) == 0x11 && (bytes[3] & 0xFF) == 0xE0;
            
            if (name.endsWith(".docx") && !isOle2Format) {
                // 扩展名是 .docx 且不是 OLE2 格式，按 OOXML 处理
                XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(bytes));
                boolean first = true;
                for (XWPFParagraph p : doc.getParagraphs()) {
                    String paraText = p.getText();
                    if (paraText != null && !paraText.trim().isEmpty()) {
                        if (!first) text.append("\n");
                        text.append(paraText);
                        first = false;
                    }
                }
                doc.close();
            } else if (name.endsWith(".doc") || isOle2Format) {
                // 扩展名是 .doc 或检测到 OLE2 格式，按 Binary DOC 处理
                HWPFDocument doc = new HWPFDocument(new ByteArrayInputStream(bytes));
                WordExtractor extractor = new WordExtractor(doc);
                boolean first = true;
                for (String para : extractor.getParagraphText()) {
                    String trimmed = para.trim();
                    if (!trimmed.isEmpty()) {
                        if (!first) text.append("\n");
                        text.append(trimmed);
                        first = false;
                    }
                }
                extractor.close();
                doc.close();
            }
        } catch (Exception e) {
            return "文档解析失败: " + e.getMessage();
        }

        return text.toString();
    }

    // 提取 Excel 文件内容为 HTML 表格
    public String extractExcelText(Integer fileId, String watermarkText) throws IOException {
        File file = getFile(fileId);
        Path path = Paths.get(file.getStoragePath());

        // 读取加密文件并解密
        byte[] encryptedBytes = Files.readAllBytes(path);
        Path storageDir = path.getParent();
        byte[] salt = encryptionService.getOrCreateSalt(storageDir);
        byte[] bytes;
        try {
            bytes = encryptionService.decrypt(encryptedBytes, salt);
        } catch (Exception e) {
            throw new IOException("文件解密失败: " + e.getMessage(), e);
        }

        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html><head><meta charset='UTF-8'>");
        html.append("<style>");
        html.append("body { font-family: Arial, sans-serif; margin: 20px; position: relative; }");
        html.append("body::before { content: '").append(escapeHtml(watermarkText != null ? watermarkText : "")).append("'; position: fixed; top: 50%; left: 50%; transform: translate(-50%, -50%) rotate(-30deg); font-size: 24px; font-weight: bold; color: rgba(70,145,255,0.12); pointer-events: none; z-index: 9999; white-space: nowrap; }");
        html.append("table { border-collapse: collapse; width: 100%; }");
        html.append("th, td { border: 1px solid #ddd; padding: 8px; text-align: left; }");
        html.append("th { background-color: #4a90d9; color: white; }");
        html.append("tr:nth-child(even) { background-color: #f9f9f9; }");
        html.append("</style></head><body>");

        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            DataFormatter formatter = new DataFormatter();

            for (int sheetIndex = 0; sheetIndex < workbook.getNumberOfSheets(); sheetIndex++) {
                Sheet sheet = workbook.getSheetAt(sheetIndex);
                String sheetName = sheet.getSheetName();

                html.append("<h3>").append(escapeHtml(sheetName)).append("</h3>");
                html.append("<table>");

                for (Row row : sheet) {
                    html.append("<tr>");
                    for (Cell cell : row) {
                        html.append("<td>").append(escapeHtml(formatter.formatCellValue(cell))).append("</td>");
                    }
                    html.append("</tr>");
                }

                html.append("</table>");
            }
        } catch (Exception e) {
            return "<html><body><p style='color:red;'>Excel 解析失败: " + escapeHtml(e.getMessage()) + "</p></body></html>";
        }

        html.append("</body></html>");
        return html.toString();
    }

    private void tryLog(Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            System.err.println("[OperationLog] Failed to write log: " + e.getMessage());
        }
    }

    private String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024.0);
        if (bytes < 1024 * 1024 * 1024) return String.format("%.1f MB", bytes / (1024.0 * 1024));
        return String.format("%.1f GB", bytes / (1024.0 * 1024 * 1024));
    }

    private jakarta.servlet.http.HttpServletRequest getCurrentRequest() {
        try {
            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            return attrs != null ? attrs.getRequest() : null;
        } catch (Exception e) {
            return null;
        }
    }
}
