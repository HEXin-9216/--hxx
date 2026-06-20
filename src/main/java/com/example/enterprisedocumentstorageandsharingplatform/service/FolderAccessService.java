package com.example.enterprisedocumentstorageandsharingplatform.service;

import com.example.enterprisedocumentstorageandsharingplatform.entity.Folder;
import com.example.enterprisedocumentstorageandsharingplatform.entity.FolderPermission;
import com.example.enterprisedocumentstorageandsharingplatform.entity.User;
import com.example.enterprisedocumentstorageandsharingplatform.repository.FolderRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Set;

/**
 * 文件夹权限裁决服务（5 项权限：view / download / upload / edit / delete）
 *
 * 规则（用户最终方案）：
 *   1. super_admin → 全 true
 *   2. dept_admin 且 folder.departmentId == user.departmentId → 全 true（本部门最高权限）
 *   3. 其它（employee）→ 沿 folder → parent → ... → root 收集 FolderPermission，OR 合并
 *   4. 跨部门访问 → 全 false
 *
 * 路径必须先满足"部门隔离"：employee 只能查本部门专属根目录。
 */
@Service
@RequiredArgsConstructor
public class FolderAccessService {

    private final FolderRepository folderRepository;
    private final FolderPermissionService folderPermissionService;
    private final UserRepository userRepository;

    public static final String ACTION_VIEW = "view";
    public static final String ACTION_DOWNLOAD = "download";
    public static final String ACTION_UPLOAD = "upload";
    public static final String ACTION_EDIT = "edit";
    public static final String ACTION_DELETE = "delete";

    /**
     * 判定某用户对某文件夹是否拥有某权限
     */
    @Transactional(readOnly = true)
    public boolean can(Integer userId, Integer folderId, String action) {
        if (userId == null || folderId == null) return false;

        User user = userRepository.findById(userId).orElse(null);
        if (user == null) return false;

        Folder folder = folderRepository.findById(folderId).orElse(null);
        if (folder == null) return false;

        // 1. super_admin：全通过
        if (user.getRole() == User.Role.super_admin) return true;

        // 2. dept_admin：仅限本部门
        if (user.getRole() == User.Role.dept_admin) {
            return folder.getDepartmentId() != null
                    && folder.getDepartmentId().equals(user.getDepartmentId());
        }

        // 3. employee：必须在本部门
        if (user.getRole() == User.Role.employee) {
            if (folder.getDepartmentId() == null
                    || !folder.getDepartmentId().equals(user.getDepartmentId())) {
                return false;
            }
            // 沿继承链收集所有 FolderPermission，OR 合并
            return collectInheritedPermission(folder, action);
        }

        return false;
    }

    /**
     * 收集 folder → root 链上所有 FolderPermission，OR 合并
     */
    private boolean collectInheritedPermission(Folder folder, String action) {
        Set<Integer> visited = new HashSet<>();
        Folder cur = folder;
        int safety = 0;
        while (cur != null && safety++ < 64) {
            if (!visited.add(cur.getId())) break; // 防环
            FolderPermission perm = folderPermissionService.getFolderPermission(cur.getId());
            if (perm != null && perm.hasPermission(action)) {
                return true;
            }
            if (cur.getParentFolderId() == null) break;
            cur = folderRepository.findById(cur.getParentFolderId()).orElse(null);
        }
        return false;
    }

    /**
     * 取用户对某文件夹 5 项权限的完整结果（前端按钮灰显用）
     */
    @Transactional(readOnly = true)
    public FolderPermissionView getEffective(Integer userId, Integer folderId) {
        FolderPermissionView v = new FolderPermissionView();
        v.userId = userId;
        v.folderId = folderId;
        v.canView = can(userId, folderId, ACTION_VIEW);
        v.canDownload = can(userId, folderId, ACTION_DOWNLOAD);
        v.canUpload = can(userId, folderId, ACTION_UPLOAD);
        v.canEdit = can(userId, folderId, ACTION_EDIT);
        v.canDelete = can(userId, folderId, ACTION_DELETE);
        return v;
    }

    /**
     * 内部简单 DTO
     */
    public static class FolderPermissionView {
        public Integer userId;
        public Integer folderId;
        public boolean canView;
        public boolean canDownload;
        public boolean canUpload;
        public boolean canEdit;
        public boolean canDelete;
    }
}
