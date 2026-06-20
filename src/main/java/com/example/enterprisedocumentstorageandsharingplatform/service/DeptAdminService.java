package com.example.enterprisedocumentstorageandsharingplatform.service;

import com.example.enterprisedocumentstorageandsharingplatform.entity.*;
import com.example.enterprisedocumentstorageandsharingplatform.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

    @Service
@RequiredArgsConstructor
public class DeptAdminService {

    private final UserRepository userRepository;
    private final FileRepository fileRepository;
    private final FolderRepository folderRepository;
    private final DepartmentRepository departmentRepository;
    private final RecycleBinRepository recycleBinRepository;
    private final FileVersionService fileVersionService;
    private final OperationLogService operationLogService;
    private final FolderPermissionService folderPermissionService;
    private final ShareRepository shareRepository;
    private final EncryptionService encryptionService;

    @Value("${app.storage.path:./storage}")
    private String storagePath;

    // ========================
    // 1. 用户管理
    // ========================

    @Transactional(readOnly = true)
    public List<User> getDepartmentUsers(Integer departmentId) {
        return userRepository.findByDepartmentIdAndNotSuperAdmin(departmentId);
    }

    @Transactional(readOnly = true)
    public List<User> searchDepartmentUsers(Integer departmentId, String keyword) {
        List<User> users = userRepository.findByDepartmentIdAndNotSuperAdmin(departmentId);
        if (keyword == null || keyword.trim().isEmpty()) return users;
        String kw = keyword.trim().toLowerCase();
        return users.stream()
                .filter(u -> (u.getUsername() != null && u.getUsername().toLowerCase().contains(kw))
                          || (u.getRealName() != null && u.getRealName().toLowerCase().contains(kw)))
                .collect(Collectors.toList());
    }

    @Transactional
    public void unlockUser(Integer userId) {
        userRepository.unlockUser(userId);
    }

    // ========================
    // 2. 文件夹管理（部门范围）
    // ========================

    // 获取本部门根文件夹列表（只包含部门共享文件夹，不包含员工个人文件夹）
    @Transactional(readOnly = true)
    public List<Folder> getDepartmentRootFolders(Integer departmentId) {
        if (departmentId == null) return List.of();
        return folderRepository.findRootFoldersByDepartmentIdAndNotPersonal(departmentId);
    }

    /**
     * 获取部门某父文件夹下的直接子文件夹。
     */
    @Transactional(readOnly = true)
    public List<Folder> getDepartmentSubFolders(Integer departmentId, Integer parentFolderId) {
        if (departmentId == null) return List.of();
        if (parentFolderId == null) return getDepartmentRootFolders(departmentId);
        return folderRepository.findSubFoldersByDepartmentIdAndNotPersonal(departmentId, parentFolderId);
    }

    /**
     * 获取部门所有文件夹（一次性查出来，缓存供后续使用）。
     */
    @Transactional(readOnly = true)
    public List<Folder> getAllDepartmentFolders(Integer departmentId) {
        if (departmentId == null) return List.of();
        return folderRepository.findAllFoldersByDepartmentIdAndNotPersonal(departmentId);
    }

    /**
     * 根据 parentFolderId 在部门文件夹列表中过滤子文件夹。
     */
    private List<Folder> filterSubFolders(List<Folder> allFolders, Integer parentFolderId) {
        return allFolders.stream()
                .filter(f -> Objects.equals(parentFolderId, f.getParentFolderId()))
                .sorted(Comparator.comparing(Folder::getName))
                .collect(Collectors.toList());
    }

    /**
     * 构建面包屑路径。
     */
    @Transactional(readOnly = true)
    public List<Folder> getBreadcrumb(Integer departmentId, Integer folderId) {
        List<Folder> allFolders = getAllDepartmentFolders(departmentId);
        Map<Integer, Folder> folderMap = allFolders.stream()
                .collect(Collectors.toMap(Folder::getId, f -> f, (a, b) -> a));

        List<Folder> breadcrumb = new ArrayList<>();
        Folder current = folderMap.get(folderId);
        while (current != null && Objects.equals(departmentId, current.getDepartmentId())) {
            breadcrumb.add(0, current);
            current = current.getParentFolderId() != null ? folderMap.get(current.getParentFolderId()) : null;
        }
        return breadcrumb;
    }

    /**
     * 获取本部门某文件夹下的所有文件。
     * folderId=0/null 表示根目录（直接放在本部门顶级文件夹下的文件）。
     */
    @Transactional(readOnly = true)
    public List<File> getDepartmentFilesByFolder(Integer departmentId, Integer folderId) {
        if (departmentId == null) return List.of();

        // 收集所有部门文件夹ID（含递归子文件夹）
        List<Folder> allFolders = getAllDepartmentFolders(departmentId);
        Set<Integer> allFolderIds = allFolders.stream()
                .map(Folder::getId)
                .collect(Collectors.toSet());

        if (allFolderIds.isEmpty()) return List.of();

        if (folderId == null || folderId == 0) {
            // 部门根目录：找所有 parentFolderId 在 allFolderIds 中、但 parentFolderId 不为 null 且是顶级文件夹的文件
            // 即：直接放在本部门顶级文件夹里的文件
            Set<Integer> rootFolderIds = allFolders.stream()
                    .filter(f -> f.getParentFolderId() == null)
                    .map(Folder::getId)
                    .collect(Collectors.toSet());

            if (rootFolderIds.isEmpty()) return List.of();
            return fileRepository.findByDepartmentFolderIds(rootFolderIds.stream().toList());
        }

        // 指定文件夹：先确保该文件夹属于本部门
        if (!allFolderIds.contains(folderId)) return List.of();
        return fileRepository.findByFolderIdAndIsDeletedFalse(folderId);
    }

    /**
     * 获取本部门某文件夹下（包括子文件夹）的所有文件（递归）。
     */
    @Transactional(readOnly = true)
    public List<File> getDepartmentFilesRecursive(Integer departmentId, Integer folderId) {
        if (departmentId == null) return List.of();

        List<Folder> allFolders = getAllDepartmentFolders(departmentId);
        Set<Integer> allFolderIds = allFolders.stream()
                .map(Folder::getId)
                .collect(Collectors.toSet());

        if (allFolderIds.isEmpty()) return List.of();

        if (folderId == null || folderId == 0) {
            // 全部文件
            return fileRepository.findByDepartmentFolderIds(allFolderIds.stream().toList());
        }

        if (!allFolderIds.contains(folderId)) return List.of();

        // 收集该文件夹及其所有子文件夹ID
        Set<Integer> targetFolderIds = collectAllDescendantFolderIds(folderId, allFolders);

        return fileRepository.findByDepartmentFolderIds(targetFolderIds.stream().toList());
    }

    /**
     * 在部门文件夹范围内递归收集所有子文件夹ID（含自身）。
     */
    private Set<Integer> collectAllDescendantFolderIds(Integer parentId, List<Folder> allFolders) {
        Set<Integer> result = new HashSet<>();
        result.add(parentId);
        for (Folder f : allFolders) {
            if (Objects.equals(parentId, f.getParentFolderId())) {
                result.addAll(collectAllDescendantFolderIds(f.getId(), allFolders));
            }
        }
        return result;
    }

    /**
     * 在本部门范围内搜索文件。
     */
    @Transactional(readOnly = true)
    public List<File> searchDepartmentFiles(Integer departmentId, String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) return List.of();
        List<Folder> allFolders = getAllDepartmentFolders(departmentId);
        if (allFolders.isEmpty()) return List.of();
        List<Integer> allFolderIds = allFolders.stream().map(Folder::getId).toList();
        return fileRepository.searchByNameInDepartment(keyword.trim(), allFolderIds);
    }

    /**
     * 检查某文件ID是否属于本部门。
     */
    private boolean isFileInDepartment(Integer fileId, Integer departmentId) {
        if (fileId == null || departmentId == null) return false;
        File file = fileRepository.findById(fileId).orElse(null);
        return file != null && isFileInDepartment(file, departmentId);
    }

    private boolean isFileInDepartment(File file, Integer departmentId) {
        if (file == null || departmentId == null) return false;
        // 通过文件所在文件夹检查
        if (file.getFolderId() != null) {
            Folder folder = folderRepository.findById(file.getFolderId()).orElse(null);
            if (folder != null && departmentId.equals(folder.getDepartmentId())) {
                return true;
            }
        }
        // 通过上传用户所属部门检查
        if (file.getUploadUserId() != null) {
            User u = userRepository.findById(file.getUploadUserId()).orElse(null);
            if (u != null && departmentId.equals(u.getDepartmentId())) {
                return true;
            }
        }
        return false;
    }

    private boolean isFolderInDepartment(Integer folderId, Integer departmentId) {
        if (folderId == null || departmentId == null) return false;
        Folder folder = folderRepository.findById(folderId).orElse(null);
        return folder != null && departmentId.equals(folder.getDepartmentId());
    }

    // ========================
    // 3. 文件 CRUD（部门范围）
    // ========================

    @Transactional
    public File uploadToDepartment(MultipartFile multipart, Integer folderId, Integer userId, Integer departmentId) throws IOException {
        // 如果未指定文件夹，使用部门根文件夹
        if (folderId == null || folderId == 0) {
            Department dept = departmentRepository.findById(departmentId).orElse(null);
            if (dept != null && dept.getRootFolderId() != null) {
                folderId = dept.getRootFolderId();
            } else {
                throw new IllegalStateException("无法获取部门根文件夹，请先创建部门文件夹");
            }
        } else {
            // 安全检查
            if (!isFolderInDepartment(folderId, departmentId)) {
                throw new IllegalStateException("无权向该文件夹上传文件");
            }
        }

        Path uploadDir = Paths.get(storagePath, "files", String.valueOf(folderId));
        Files.createDirectories(uploadDir);

        String originalFilename = multipart.getOriginalFilename();
        String ext = "";
        if (originalFilename != null && originalFilename.contains(".")) {
            ext = originalFilename.substring(originalFilename.lastIndexOf("."));
        }
        String storedName = UUID.randomUUID() + ext;
        Path target = uploadDir.resolve(storedName);

        // 读取文件内容并加密
        byte[] fileBytes = multipart.getBytes();
        byte[] salt = encryptionService.getOrCreateSalt(uploadDir);
        byte[] encryptedBytes;
        try {
            encryptedBytes = encryptionService.encrypt(fileBytes, salt);
        } catch (Exception e) {
            throw new IOException("文件加密失败: " + e.getMessage(), e);
        }
        Files.write(target, encryptedBytes);

        File file = new File();
        file.setName(originalFilename);
        file.setFolderId(folderId);  // 已经是有效值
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

        logSuccess(userId, OperationLogService.TYPE_FILE_UPLOAD, "FILE", saved.getId(),
                "上传文件: " + originalFilename + " (" + formatSize(multipart.getSize()) + ")");
        return saved;
    }

    @Transactional
    public void deleteFile(Integer fileId, Integer deletedBy, Integer departmentId) {
        File file = fileRepository.findById(fileId).orElseThrow(() -> new IllegalStateException("文件不存在"));
        if (!isFileInDepartment(file, departmentId)) {
            throw new IllegalStateException("无权删除该文件");
        }

        String fileName = file.getName();

        // 加入回收站
        RecycleBin rb = new RecycleBin();
        rb.setResourceType(RecycleBin.ResourceType.file);
        rb.setResourceId(fileId);
        rb.setOriginalPath(fileName);
        rb.setDeletedBy(deletedBy);
        rb.setDeletedTime(LocalDateTime.now());
        recycleBinRepository.save(rb);

        file.setIsDeleted(true);
        file.setUpdatedAt(LocalDateTime.now());
        fileRepository.save(file);

        // 删除物理文件
        try {
            Path path = Paths.get(file.getStoragePath());
            if (Files.exists(path)) Files.delete(path);
        } catch (IOException ignored) {}

        logSuccess(deletedBy, OperationLogService.TYPE_FILE_DELETE, "FILE", fileId, "删除文件: " + fileName);
    }

    @Transactional
    public File renameFile(Integer fileId, String newName, Integer userId, Integer departmentId) {
        File file = fileRepository.findById(fileId).orElseThrow(() -> new IllegalStateException("文件不存在"));
        if (!isFileInDepartment(file, departmentId)) {
            throw new IllegalStateException("无权重命名该文件");
        }
        String oldName = file.getName();
        file.setName(newName);
        file.setUpdatedAt(LocalDateTime.now());
        File saved = fileRepository.save(file);
        logSuccess(userId, OperationLogService.TYPE_FILE_RENAME, "FILE", fileId, "重命名: " + oldName + " -> " + newName);
        return saved;
    }

    @Transactional(readOnly = true)
    public byte[] previewFile(Integer fileId, Integer departmentId) throws IOException {
        File file = fileRepository.findById(fileId).orElseThrow(() -> new IllegalStateException("文件不存在"));
        if (!isFileInDepartment(file, departmentId)) {
            throw new IllegalStateException("无权预览该文件");
        }
        Path path = Paths.get(file.getStoragePath());
        if (!Files.exists(path)) throw new IOException("文件不存在");

        // 读取加密文件并解密
        byte[] encryptedBytes = Files.readAllBytes(path);
        byte[] salt = encryptionService.getOrCreateSalt(path.getParent());
        try {
            return encryptionService.decrypt(encryptedBytes, salt);
        } catch (Exception e) {
            throw new IOException("文件解密失败: " + e.getMessage(), e);
        }
    }

    @Transactional(readOnly = true)
    public byte[] downloadFile(Integer fileId, Integer userId, Integer departmentId) throws IOException {
        File file = fileRepository.findById(fileId).orElseThrow(() -> new IllegalStateException("文件不存在"));
        if (!isFileInDepartment(file, departmentId)) {
            throw new IllegalStateException("无权下载该文件");
        }
        Path path = Paths.get(file.getStoragePath());
        if (!Files.exists(path)) throw new IOException("文件不存在");
        logSuccess(userId, OperationLogService.TYPE_FILE_DOWNLOAD, "FILE", fileId, "下载文件: " + file.getName());

        // 读取加密文件并解密
        byte[] encryptedBytes = Files.readAllBytes(path);
        byte[] salt = encryptionService.getOrCreateSalt(path.getParent());
        try {
            return encryptionService.decrypt(encryptedBytes, salt);
        } catch (Exception e) {
            throw new IOException("文件解密失败: " + e.getMessage(), e);
        }
    }

    @Transactional(readOnly = true)
    public File getFileInfo(Integer fileId, Integer departmentId) {
        File file = fileRepository.findById(fileId).orElseThrow(() -> new IllegalStateException("文件不存在"));
        if (!isFileInDepartment(file, departmentId)) {
            throw new IllegalStateException("无权访问该文件");
        }
        return file;
    }

    @Transactional(readOnly = true)
    public String getFileContent(Integer fileId, Integer departmentId) throws IOException {
        File file = getFileInfo(fileId, departmentId);
        Path path = Paths.get(file.getStoragePath());

        // 读取加密文件并解密
        byte[] encryptedBytes = Files.readAllBytes(path);
        byte[] salt = encryptionService.getOrCreateSalt(path.getParent());
        byte[] bytes;
        try {
            bytes = encryptionService.decrypt(encryptedBytes, salt);
        } catch (Exception e) {
            throw new IOException("文件解密失败: " + e.getMessage(), e);
        }
        return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
    }

    @Transactional
    public File saveFileContent(Integer fileId, String content, Integer userId, Integer departmentId) throws IOException {
        File file = getFileInfo(fileId, departmentId);
        Path uploadDir = Paths.get(storagePath, "files", String.valueOf(file.getFolderId() != null ? file.getFolderId() : 0));
        Files.createDirectories(uploadDir);

        String storedName = UUID.randomUUID() + getExtension(file.getName());
        Path newPath = uploadDir.resolve(storedName);

        // 保存内容并加密
        byte[] bytes = content.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] salt = encryptionService.getOrCreateSalt(uploadDir);
        byte[] encryptedBytes;
        try {
            encryptedBytes = encryptionService.encrypt(bytes, salt);
        } catch (Exception e) {
            throw new IOException("文件加密失败: " + e.getMessage(), e);
        }
        Files.write(newPath, encryptedBytes);

        FileVersion version = new FileVersion();
        version.setFileId(file.getId());
        version.setVersionNumber((int) fileVersionService.countByFileId(fileId) + 1);
        version.setStoragePath(newPath.toString());
        version.setFileSize((long) bytes.length);
        version.setUploadedBy(userId);
        version.setChangeDesc("在线编辑保存");
        fileVersionService.save(version);

        file.setCurrentVersionId(version.getId());
        file.setFileSize((long) bytes.length);
        file.setStoragePath(newPath.toString());
        file.setMimeType("text/plain");
        file.setUpdatedAt(LocalDateTime.now());
        File saved = fileRepository.save(file);

        logSuccess(userId, OperationLogService.TYPE_FILE_EDIT, "FILE", fileId, "在线编辑: " + file.getName());
        return saved;
    }

    // ========================
    // 4. 文件夹 CRUD（部门范围）
    // ========================

    @Transactional
    public Folder createFolder(String name, Integer parentFolderId, Integer departmentId, Integer userId) {
        // 安全检查
        if (parentFolderId != null && !isFolderInDepartment(parentFolderId, departmentId)) {
            throw new IllegalStateException("无权在该位置创建文件夹");
        }

        Folder folder = new Folder();
        folder.setName(name);
        folder.setParentFolderId(parentFolderId);
        folder.setDepartmentId(departmentId);
        folder.setIsPersonal(false);
        folder.setRequiresUploadApproval(true);
        Folder saved = folderRepository.save(folder);

        // === 关键修复：创建文件夹后立即设置权限 ===
        if (folderPermissionService != null) {
            FolderPermission perm = folderPermissionService.getFolderPermission(saved.getId());
            perm.setCanUpload(true);
            perm.setCanEdit(true);
            folderPermissionService.savePermission(perm);
        }

        logSuccess(userId, OperationLogService.TYPE_FOLDER_CREATE, "FOLDER", saved.getId(), "创建文件夹: " + name);
        return saved;
    }

    @Transactional
    public Folder renameFolder(Integer folderId, String newName, Integer userId, Integer departmentId) {
        Folder folder = folderRepository.findById(folderId)
                .orElseThrow(() -> new IllegalStateException("文件夹不存在"));
        if (!departmentId.equals(folder.getDepartmentId())) {
            throw new IllegalStateException("无权重命名该文件夹");
        }
        String oldName = folder.getName();
        folder.setName(newName);
        folder.setUpdatedAt(LocalDateTime.now());
        Folder saved = folderRepository.save(folder);
        logSuccess(userId, OperationLogService.TYPE_FOLDER_RENAME, "FOLDER", folderId, "重命名文件夹: " + oldName + " -> " + newName);
        return saved;
    }

    @Transactional
    public void deleteFolder(Integer folderId, Integer deletedBy, Integer departmentId) {
        Folder folder = folderRepository.findById(folderId)
                .orElseThrow(() -> new IllegalStateException("文件夹不存在"));
        if (!departmentId.equals(folder.getDepartmentId())) {
            throw new IllegalStateException("无权删除该文件夹");
        }

        List<Folder> allFolders = getAllDepartmentFolders(departmentId);
        Set<Integer> allFolderIds = allFolders.stream().map(Folder::getId).collect(Collectors.toSet());

        // 收集所有子文件夹（含自身）
        Set<Integer> childFolderIds = collectAllDescendantFolderIds(folderId, allFolders);

        // 删除所有子文件
        for (Integer fId : childFolderIds) {
            List<File> files = fileRepository.findByFolderIdAndIsDeletedFalse(fId);
            for (File file : files) {
                RecycleBin rb = new RecycleBin();
                rb.setResourceType(RecycleBin.ResourceType.file);
                rb.setResourceId(file.getId());
                rb.setOriginalPath(file.getName());
                rb.setDeletedBy(deletedBy);
                rb.setDeletedTime(LocalDateTime.now());
                recycleBinRepository.save(rb);
                file.setIsDeleted(true);
                file.setUpdatedAt(LocalDateTime.now());
                fileRepository.save(file);
                try {
                    Path p = Paths.get(file.getStoragePath());
                    if (Files.exists(p)) Files.delete(p);
                } catch (IOException ignored) {}
            }
        }

        // 回收站记录
        RecycleBin rb = new RecycleBin();
        rb.setResourceType(RecycleBin.ResourceType.folder);
        rb.setResourceId(folderId);
        rb.setOriginalPath(folder.getName());
        rb.setDeletedBy(deletedBy);
        rb.setDeletedTime(LocalDateTime.now());
        recycleBinRepository.save(rb);

        // 物理删除文件夹记录（叶子节点先删）
        for (Integer fId : childFolderIds) {
            if (!fId.equals(folderId)) {
                folderRepository.deleteByIdDirect(fId);
            }
        }
        folderRepository.deleteByIdDirect(folderId);

        logSuccess(deletedBy, OperationLogService.TYPE_FOLDER_DELETE, "FOLDER", folderId,
                "删除文件夹（含 " + childFolderIds.size() + " 个子文件夹）");
    }

    // ========================
    // 5. 版本管理（部门范围）
    // ========================

    @Transactional(readOnly = true)
    public List<FileVersion> getFileVersions(Integer fileId, Integer departmentId) {
        getFileInfo(fileId, departmentId); // 权限检查
        return fileVersionService.findByFileId(fileId);
    }

    @Transactional
    public File rollbackFileVersion(Integer fileId, Integer versionId, Integer userId, Integer departmentId) throws IOException {
        File file = getFileInfo(fileId, departmentId);
        FileVersion targetVersion = fileVersionService.getVersion(versionId);
        if (!targetVersion.getFileId().equals(fileId)) {
            throw new IllegalArgumentException("版本不属于该文件");
        }

        Path oldPath = Paths.get(targetVersion.getStoragePath());
        if (!Files.exists(oldPath)) {
            throw new IOException("版本文件不存在");
        }

        // 读取旧版本文件并解密
        byte[] oldEncryptedBytes = Files.readAllBytes(oldPath);
        byte[] oldSalt = encryptionService.getOrCreateSalt(oldPath.getParent());
        byte[] decryptedBytes;
        try {
            decryptedBytes = encryptionService.decrypt(oldEncryptedBytes, oldSalt);
        } catch (Exception e) {
            throw new IOException("版本文件解密失败: " + e.getMessage(), e);
        }

        String ext = getExtension(file.getName());
        String storedName = UUID.randomUUID() + ext;
        Path uploadDir = Paths.get(storagePath, "files", String.valueOf(file.getFolderId() != null ? file.getFolderId() : 0));
        Files.createDirectories(uploadDir);
        Path newPath = uploadDir.resolve(storedName);

        // 加密后写入新文件
        byte[] newSalt = encryptionService.getOrCreateSalt(uploadDir);
        byte[] newEncryptedBytes;
        try {
            newEncryptedBytes = encryptionService.encrypt(decryptedBytes, newSalt);
        } catch (Exception e) {
            throw new IOException("版本文件加密失败: " + e.getMessage(), e);
        }
        Files.write(newPath, newEncryptedBytes);

        FileVersion newVersion = new FileVersion();
        newVersion.setFileId(fileId);
        newVersion.setVersionNumber((int) fileVersionService.countByFileId(fileId) + 1);
        newVersion.setStoragePath(newPath.toString());
        newVersion.setFileSize(targetVersion.getFileSize());
        newVersion.setChangeDesc("回滚到版本 " + targetVersion.getVersionNumber());
        FileVersion savedVersion = fileVersionService.save(newVersion);

        file.setStoragePath(newPath.toString());
        file.setFileSize(targetVersion.getFileSize());
        file.setCurrentVersionId(savedVersion.getId());
        file.setUpdatedAt(LocalDateTime.now());
        File saved = fileRepository.save(file);

        logSuccess(userId, OperationLogService.TYPE_FILE_ROLLBACK, "FILE", fileId,
                "回滚文件版本: " + file.getName() + " -> 版本 " + targetVersion.getVersionNumber());
        return saved;
    }

    // ========================
    // 6. 回收站（部门范围）
    // ========================

    @Transactional(readOnly = true)
    public List<RecycleBin> getDepartmentRecycleBin(Integer departmentId) {
        if (departmentId == null) return List.of();
        List<User> users = userRepository.findByDepartmentIdAndNotSuperAdmin(departmentId);
        Set<Integer> userIds = users.stream().map(User::getId).collect(Collectors.toSet());
        if (userIds.isEmpty()) return List.of();

        return recycleBinRepository.findAll().stream()
                .filter(r -> r.getDeletedBy() != null && userIds.contains(r.getDeletedBy()))
                .collect(Collectors.toList());
    }

    @Transactional
    public void restoreRecycleBinItem(Integer recycleBinId, Integer userId, Integer departmentId) {
        RecycleBin record = recycleBinRepository.findById(recycleBinId)
                .orElseThrow(() -> new IllegalStateException("记录不存在"));

        List<User> users = userRepository.findByDepartmentIdAndNotSuperAdmin(departmentId);
        Set<Integer> userIds = users.stream().map(User::getId).collect(Collectors.toSet());
        if (record.getDeletedBy() == null || !userIds.contains(record.getDeletedBy())) {
            throw new IllegalStateException("无权恢复该记录");
        }

        recycleBinRepository.deleteById(recycleBinId);

        if (record.getResourceType() == RecycleBin.ResourceType.file) {
            File file = fileRepository.findById(record.getResourceId()).orElse(null);
            if (file != null) {
                file.setIsDeleted(false);
                file.setUpdatedAt(LocalDateTime.now());
                fileRepository.save(file);
            }
        }
        logSuccess(userId, OperationLogService.TYPE_RECYCLE_RESTORE,
                record.getResourceType().name(), record.getResourceId(),
                "恢复: " + record.getOriginalPath());
    }

    @Transactional
    public void permanentlyDeleteRecycleBinItem(Integer recycleBinId, Integer userId, Integer departmentId) {
        RecycleBin record = recycleBinRepository.findById(recycleBinId)
                .orElseThrow(() -> new IllegalStateException("记录不存在"));

        List<User> users = userRepository.findByDepartmentIdAndNotSuperAdmin(departmentId);
        Set<Integer> userIds = users.stream().map(User::getId).collect(Collectors.toSet());
        if (record.getDeletedBy() == null || !userIds.contains(record.getDeletedBy())) {
            throw new IllegalStateException("无权删除该记录");
        }
        recycleBinRepository.deleteById(recycleBinId);
        logSuccess(userId, OperationLogService.TYPE_RECYCLE_PURGE,
                record.getResourceType().name(), record.getResourceId(),
                "彻底删除: " + record.getOriginalPath());
    }

    // ========================
    // 7. 统计
    // ========================

    @Transactional(readOnly = true)
    public Map<String, Object> getDepartmentStats(Integer departmentId) {
        List<User> users = userRepository.findByDepartmentIdAndNotSuperAdmin(departmentId);
        List<Folder> allFolders = getAllDepartmentFolders(departmentId);
        Set<Integer> allFolderIds = allFolders.stream().map(Folder::getId).collect(Collectors.toSet());

        List<File> files = allFolderIds.isEmpty()
                ? List.of()
                : fileRepository.findByDepartmentFolderIds(allFolderIds.stream().toList());

        List<RecycleBin> recycleBin = getDepartmentRecycleBin(departmentId);

        long totalSize = files.stream()
                .mapToLong(f -> f.getFileSize() != null ? f.getFileSize() : 0)
                .sum();

        Map<String, Object> stats = new HashMap<>();
        stats.put("userCount", users.size());
        stats.put("fileCount", files.size());
        stats.put("totalSize", totalSize);
        stats.put("recycleBinCount", recycleBin.size());
        return stats;
    }

    // ========================
    // 辅助方法
    // ========================

    private void logSuccess(Integer userId, String type, String targetType, Integer targetId, String detail) {
        try {
            if (operationLogService != null) {
                operationLogService.logSuccess(userId, type, targetType, targetId, detail, null);
            }
        } catch (Exception e) {
            System.err.println("[DeptAdmin] Log failed: " + e.getMessage());
        }
    }

    private String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024.0);
        if (bytes < 1024 * 1024 * 1024) return String.format("%.1f MB", bytes / (1024.0 * 1024));
        return String.format("%.1f GB", bytes / (1024.0 * 1024 * 1024));
    }

    private String getExtension(String filename) {
        if (filename == null || !filename.contains(".")) return "";
        return filename.substring(filename.lastIndexOf("."));
    }

    // ========================
    // 10. 分享管理（部门范围）
    // ========================

    /**
     * 获取本部门的分享记录（部门内共享的分享）
     */
    @Transactional(readOnly = true)
    public List<Share> getDepartmentShares(Integer departmentId) {
        if (departmentId == null) return List.of();
        // 获取本部门所有用户ID
        List<User> members = userRepository.findByDepartmentIdAndNotSuperAdmin(departmentId);
        Set<Integer> memberIds = members.stream().map(User::getId).collect(Collectors.toSet());
        if (memberIds.isEmpty()) return List.of();

        // 获取所有分享记录，筛选出本部门用户创建的或目标范围包含本部门的分享
        List<Share> allShares = shareRepository.findAll();
        return allShares.stream()
                .filter(s -> {
                    // 1. 创建者是本部门用户
                    if (memberIds.contains(s.getCreatedBy())) return true;
                    // 2. 目标类型是部门且目标是本部门
                    if (s.getTargetType() == Share.TargetType.department
                            && departmentId.equals(s.getTargetId())) return true;
                    // 3. 目标类型是所有用户（包含本部门）
                    if (s.getTargetType() == Share.TargetType.all) return true;
                    return false;
                })
                .sorted(Comparator.comparing(Share::getCreatedAt).reversed())
                .collect(Collectors.toList());
    }

    /**
     * 取消部门内的分享
     */
    @Transactional
    public void cancelShare(Integer shareId, Integer userId, Integer departmentId) {
        Share share = shareRepository.findById(shareId)
                .orElseThrow(() -> new IllegalStateException("分享不存在"));

        // 安全检查：创建者必须是本部门用户
        List<User> members = userRepository.findByDepartmentIdAndNotSuperAdmin(departmentId);
        Set<Integer> memberIds = members.stream().map(User::getId).collect(Collectors.toSet());
        if (!memberIds.contains(share.getCreatedBy())) {
            throw new IllegalStateException("无权取消此分享");
        }

        share.setIsActive(false);
        shareRepository.save(share);
    }
}
