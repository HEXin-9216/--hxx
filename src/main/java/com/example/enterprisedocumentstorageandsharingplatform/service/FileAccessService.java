package com.example.enterprisedocumentstorageandsharingplatform.service;

import com.example.enterprisedocumentstorageandsharingplatform.entity.File;
import com.example.enterprisedocumentstorageandsharingplatform.entity.Folder;
import com.example.enterprisedocumentstorageandsharingplatform.entity.User;
import com.example.enterprisedocumentstorageandsharingplatform.repository.FileRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.FolderRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 文件级权限裁决（5 项权限：view / download / upload / edit / delete）
 *
 * 裁决顺序（用户最终方案）：
 *   1. super_admin → 全 true
 *   2. dept_admin 且 file.folder.departmentId == user.departmentId → 全 true
 *   3. employee + 文件所有者（uploadUserId == userId）→ view/download/edit/delete 都 true（upload 不算，upload 是文件夹概念）
 *   4. 其它 → 委派 FolderAccessService.can（按所在文件夹 + 5 项权限 OR 继承）
 */
@Service
@RequiredArgsConstructor
public class FileAccessService {

    private final FileRepository fileRepository;
    private final FolderRepository folderRepository;
    private final UserRepository userRepository;
    private final FolderAccessService folderAccessService;

    public static final String ACTION_VIEW = FolderAccessService.ACTION_VIEW;
    public static final String ACTION_DOWNLOAD = FolderAccessService.ACTION_DOWNLOAD;
    public static final String ACTION_UPLOAD = FolderAccessService.ACTION_UPLOAD;
    public static final String ACTION_EDIT = FolderAccessService.ACTION_EDIT;
    public static final String ACTION_DELETE = FolderAccessService.ACTION_DELETE;

    /**
     * 判定某用户对某文件是否拥有某权限
     */
    @Transactional(readOnly = true)
    public boolean can(Integer userId, Integer fileId, String action) {
        if (userId == null || fileId == null) return false;

        User user = userRepository.findById(userId).orElse(null);
        if (user == null) return false;

        File file = fileRepository.findById(fileId).orElse(null);
        if (file == null) return false;

        Folder folder = folderRepository.findById(file.getFolderId()).orElse(null);
        if (folder == null) return false;

        // 1. super_admin
        if (user.getRole() == User.Role.super_admin) return true;

        // 2. dept_admin（本部门）
        if (user.getRole() == User.Role.dept_admin) {
            return folder.getDepartmentId() != null
                    && folder.getDepartmentId().equals(user.getDepartmentId());
        }

        // 3. employee
        if (user.getRole() == User.Role.employee) {
            // 必须在本部门
            if (folder.getDepartmentId() == null
                    || !folder.getDepartmentId().equals(user.getDepartmentId())) {
                return false;
            }
            // 自己是上传者 → view/download/edit/delete 全 true（"upload" 是文件夹概念，不在这里加层）
            if (file.getUploadUserId() != null && file.getUploadUserId().equals(userId)) {
                if (ACTION_UPLOAD.equals(action)) {
                    return folderAccessService.can(userId, folder.getId(), ACTION_UPLOAD);
                }
                return true;
            }
            // 其它 → 委派文件夹权限（含继承）
            return folderAccessService.can(userId, folder.getId(), action);
        }

        return false;
    }

    /**
     * 完整 5 项权限（前端按钮灰显用）
     */
    @Transactional(readOnly = true)
    public FilePermissionView getEffective(Integer userId, Integer fileId) {
        File file = fileRepository.findById(fileId).orElse(null);
        if (file == null) {
            return emptyView(userId);
        }

        User user = userRepository.findById(userId).orElse(null);
        if (user != null && user.getRole() == User.Role.employee
                && file.getUploadUserId() != null && file.getUploadUserId().equals(userId)) {
            // 员工本人上传的文件：view/download/edit/delete 全有，upload 走文件夹
            FilePermissionView v = new FilePermissionView();
            v.userId = userId;
            v.fileId = fileId;
            v.folderId = file.getFolderId();
            v.canView = true;
            v.canDownload = true;
            v.canEdit = true;
            v.canDelete = true;
            v.canUpload = folderAccessService.can(userId, file.getFolderId(), ACTION_UPLOAD);
            return v;
        }

        FolderAccessService.FolderPermissionView inner = folderAccessService.getEffective(userId, file.getFolderId());
        FilePermissionView v = new FilePermissionView();
        v.userId = userId;
        v.fileId = fileId;
        v.folderId = file.getFolderId();
        v.canView = inner.canView;
        v.canDownload = inner.canDownload;
        v.canUpload = inner.canUpload;
        v.canEdit = inner.canEdit;
        v.canDelete = inner.canDelete;
        return v;
    }

    private FilePermissionView emptyView(Integer userId) {
        FilePermissionView v = new FilePermissionView();
        v.userId = userId;
        v.canView = v.canDownload = v.canUpload = v.canEdit = v.canDelete = false;
        return v;
    }

    public static class FilePermissionView {
        public Integer userId;
        public Integer fileId;
        public Integer folderId;
        public boolean canView;
        public boolean canDownload;
        public boolean canUpload;
        public boolean canEdit;
        public boolean canDelete;
    }

    @Transactional(readOnly = true)
    public boolean canView(Integer userId, File file) {
        if (file == null || userId == null) return false;
        return can(userId, file.getId(), ACTION_VIEW);
    }

    @Transactional(readOnly = true)
    public boolean canEdit(Integer userId, File file) {
        if (file == null || userId == null) return false;
        return can(userId, file.getId(), ACTION_EDIT);
    }
}
