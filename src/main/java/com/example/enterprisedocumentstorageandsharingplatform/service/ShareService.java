package com.example.enterprisedocumentstorageandsharingplatform.service;

import com.example.enterprisedocumentstorageandsharingplatform.entity.*;
import com.example.enterprisedocumentstorageandsharingplatform.repository.*;
import com.example.enterprisedocumentstorageandsharingplatform.dto.ShareDTO;
import com.example.enterprisedocumentstorageandsharingplatform.entity.Department;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ShareService {

    private final ShareRepository shareRepository;
    private final FileRepository fileRepository;
    private final FolderRepository folderRepository;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final PasswordEncoder passwordEncoder;
    private OperationLogService operationLogService;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    @org.springframework.beans.factory.annotation.Autowired
    public void setOperationLogService(OperationLogService operationLogService) {
        this.operationLogService = operationLogService;
    }

    @Transactional
    public Share createShare(Integer userId, Share.ResourceType resourceType, Integer resourceId,
                            LocalDateTime expireTime, String password, String remark,
                            Share.TargetType targetType, Integer targetId) {
        // 权限校验：用户必须对资源有操作权限
        validateSharePermission(userId, resourceType, resourceId);

        // 生成唯一分享令牌
        String shareToken = generateShareToken();

        Share share = new Share();
        share.setResourceType(resourceType);
        share.setResourceId(resourceId);
        share.setCreatedBy(userId);
        share.setShareToken(shareToken);
        share.setExpireTime(expireTime);
        share.setRemark(remark);
        share.setIsActive(true);

        // 设置分享目标范围
        if (targetType != null) {
            share.setTargetType(targetType);
            share.setTargetId(targetId);
        } else {
            share.setTargetType(Share.TargetType.all);  // 默认为所有人
        }

        // 密码加密存储
        if (password != null && !password.isEmpty()) {
            share.setSharePassword(passwordEncoder.encode(password));
        }

        Share saved = shareRepository.save(share);

        String resourceName = getResourceName(share);
        String targetDesc = getTargetDescription(targetType, targetId);
        tryLog(() -> operationLogService.logSuccess(userId, OperationLogService.TYPE_FILE_SHARE,
                resourceType.name(), resourceId,
                "分享文件/文件夹: " + resourceName + (targetDesc != null ? " -> " + targetDesc : ""), getCurrentRequest()));

        return saved;
    }

    // 兼容旧方法
    @Transactional
    public Share createShare(Integer userId, Share.ResourceType resourceType, Integer resourceId,
                            LocalDateTime expireTime, String password, String remark) {
        return createShare(userId, resourceType, resourceId, expireTime, password, remark, null, null);
    }

    /**
     * 部门管理员审批通过后替员工创建分享。
     * 由于是管理员代为创建，跳过常规权限校验（权限已在审批流程中验证）。
     */
    @Transactional
    public Share createShareForApproval(Integer requesterId, Share.ResourceType resourceType, Integer resourceId,
                                        LocalDateTime expireTime, String password, String remark,
                                        Share.TargetType targetType, Integer targetId) {
        String shareToken = generateShareToken();

        Share share = new Share();
        share.setResourceType(resourceType);
        share.setResourceId(resourceId);
        share.setCreatedBy(requesterId);
        share.setShareToken(shareToken);
        share.setExpireTime(expireTime);
        share.setRemark(remark);
        share.setIsActive(true);

        if (targetType != null) {
            share.setTargetType(targetType);
            share.setTargetId(targetId);
        } else {
            share.setTargetType(Share.TargetType.all);
        }

        if (password != null && !password.isEmpty()) {
            share.setSharePassword(passwordEncoder.encode(password));
        }

        Share saved = shareRepository.save(share);

        String resourceName = getResourceName(share);
        String targetDesc = getTargetDescription(targetType, targetId);
        tryLog(() -> operationLogService.logSuccess(requesterId, OperationLogService.TYPE_FILE_SHARE,
                resourceType.name(), resourceId,
                "审批通过生成分享: " + resourceName + (targetDesc != null ? " -> " + targetDesc : ""), getCurrentRequest()));

        return saved;
    }

    private String getTargetDescription(Share.TargetType targetType, Integer targetId) {
        if (targetType == null || targetType == Share.TargetType.all) {
            return "所有人";
        } else if (targetType == Share.TargetType.department && targetId != null) {
            Optional<Department> dept = departmentRepository.findById(targetId);
            return "部门: " + dept.map(Department::getName).orElse("ID=" + targetId);
        } else if (targetType == Share.TargetType.user && targetId != null) {
            Optional<User> user = userRepository.findById(targetId);
            return "用户: " + user.map(u -> u.getRealName() != null ? u.getRealName() : u.getUsername()).orElse("ID=" + targetId);
        }
        return null;
    }

    @Transactional(readOnly = true)
    public Share validateShare(String shareToken, String password) {
        Optional<Share> shareOpt = shareRepository.findByShareToken(shareToken);

        if (shareOpt.isEmpty()) {
            throw new ShareException("分享链接不存在");
        }

        Share share = shareOpt.get();

        // 检查是否已失效
        if (!share.getIsActive()) {
            throw new ShareException("分享链接已被取消");
        }

        // 检查是否过期
        if (share.getExpireTime() != null && share.getExpireTime().isBefore(LocalDateTime.now())) {
            throw new ShareException("分享链接已过期");
        }

        // 验证密码
        if (share.getSharePassword() != null && !share.getSharePassword().isEmpty()) {
            if (password == null || !passwordEncoder.matches(password, share.getSharePassword())) {
                throw new ShareException("访问密码错误");
            }
        }

        return share;
    }

    @Transactional(readOnly = true)
    public Object getSharedResource(String shareToken, String password) {
        Share share = validateShare(shareToken, password);

        File file = fileRepository.findById(share.getResourceId())
                .orElseThrow(() -> new ShareException("文件不存在"));
        return file;
    }

    @Transactional(readOnly = true)
    public List<ShareDTO> getMyShares(Integer userId) {
        List<Share> shares = shareRepository.findByCreatedBy(userId);

        return shares.stream().map(share -> {
            String resourceName = getResourceName(share);
            return ShareDTO.fromShare(share, resourceName);
        }).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<ShareDTO> getAllShares() {
        List<Share> shares = shareRepository.findAllOrderByCreatedAtDesc();

        return shares.stream().map(share -> {
            String resourceName = getResourceName(share);
            User creator = userRepository.findById(share.getCreatedBy()).orElse(null);
            String creatorName = creator != null ? creator.getRealName() : "[用户不存在]";
            return ShareDTO.fromShareWithCreator(share, resourceName, creatorName);
        }).collect(Collectors.toList());
    }

    @Transactional
    public void cancelShareByAdmin(Integer shareId) {
        Share share = shareRepository.findById(shareId)
                .orElseThrow(() -> new ShareException("分享记录不存在"));

        share.setIsActive(false);
        shareRepository.save(share);
    }

    private String getResourceName(Share share) {
        if (share.getResourceType() == Share.ResourceType.file) {
            Optional<File> file = fileRepository.findById(share.getResourceId());
            return file.map(File::getName).orElse("[文件不存在]");
        } else if (share.getResourceType() == Share.ResourceType.folder) {
            Optional<Folder> folder = folderRepository.findById(share.getResourceId());
            return folder.map(Folder::getName).orElse("[文件夹不存在]");
        }
        return "[未知资源]";
    }

    @Transactional(readOnly = true)
    public Share getShareBasicInfo(String shareToken) {
        Share share = shareRepository.findByShareToken(shareToken)
                .orElseThrow(() -> new ShareException("分享链接不存在"));

        // 检查是否已失效
        if (!share.getIsActive()) {
            throw new ShareException("分享链接已被取消");
        }

        // 检查是否过期
        if (share.getExpireTime() != null && share.getExpireTime().isBefore(LocalDateTime.now())) {
            throw new ShareException("分享链接已过期");
        }

        return share;
    }

    @Transactional
    public void cancelShare(Integer shareId, Integer userId) {
        Share share = shareRepository.findById(shareId)
                .orElseThrow(() -> new ShareException("分享记录不存在"));

        // 只有创建者可以取消分享
        if (!share.getCreatedBy().equals(userId)) {
            throw new ShareException("无权取消此分享");
        }

        String resourceName = getResourceName(share);
        share.setIsActive(false);
        shareRepository.save(share);

        tryLog(() -> operationLogService.logSuccess(userId, OperationLogService.TYPE_FILE_SHARE_CANCEL,
                share.getResourceType().name(), share.getResourceId(),
                "取消分享: " + resourceName, getCurrentRequest()));
    }

    @Transactional
    public void deactivateExpiredShares() {
        List<Share> allActive = shareRepository.findAllActive();
        LocalDateTime now = LocalDateTime.now();

        for (Share share : allActive) {
            if (share.getExpireTime() != null && share.getExpireTime().isBefore(now)) {
                share.setIsActive(false);
                shareRepository.save(share);
            }
        }
    }

    /**
     * 校验用户是否有权分享该资源
     * 超级管理员：可以分享所有文件（全局文件 + 个人文件）
     * 部门管理员：可以分享部门文件 + 个人文件
     * 普通员工：可以分享个人文件
     */
    private void validateSharePermission(Integer userId, Share.ResourceType resourceType, Integer resourceId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ShareException("用户不存在"));

        User.Role role = user.getRole();

        if (role == User.Role.super_admin) {
            // 超级管理员可以分享任何文件，无需额外校验
            return;
        }

        if (resourceType == Share.ResourceType.file) {
            File file = fileRepository.findById(resourceId)
                    .orElseThrow(() -> new ShareException("文件不存在"));

            if (file.getIsDeleted()) {
                throw new ShareException("文件已被删除，无法分享");
            }

            // 获取文件所在的文件夹
            Folder folder = folderRepository.findById(file.getFolderId())
                    .orElseThrow(() -> new ShareException("文件所属文件夹不存在"));

            // 校验权限
            if (!hasSharePermission(user, file, folder)) {
                throw new ShareException("您没有权限分享此文件");
            }

        } else if (resourceType == Share.ResourceType.folder) {
            Folder folder = folderRepository.findById(resourceId)
                    .orElseThrow(() -> new ShareException("文件夹不存在"));

            // 校验权限
            if (!hasFolderSharePermission(user, folder)) {
                throw new ShareException("您没有权限分享此文件夹");
            }
        }
    }

    private boolean hasSharePermission(User user, File file, Folder folder) {
        User.Role role = user.getRole();
        Integer userId = user.getId();
        Integer deptId = user.getDepartmentId();

        // 1. 文件上传者（个人文件）
        if (file.getUploadUserId() != null && file.getUploadUserId().equals(userId)) {
            return true;
        }

        // 2. 个人文件夹中的文件
        if (Boolean.TRUE.equals(folder.getIsPersonal()) && folder.getOwnerUserId() != null
                && folder.getOwnerUserId().equals(userId)) {
            return true;
        }

        // 3. 部门文件夹中的文件
        if (role == User.Role.dept_admin || role == User.Role.employee) {
            if (folder.getDepartmentId() != null && folder.getDepartmentId().equals(deptId)) {
                return true;
            }
        }

        return false;
    }

    private boolean hasFolderSharePermission(User user, Folder folder) {
        User.Role role = user.getRole();
        Integer userId = user.getId();
        Integer deptId = user.getDepartmentId();

        // 1. 文件夹所有者（个人文件夹）
        if (folder.getOwnerUserId() != null && folder.getOwnerUserId().equals(userId)) {
            return true;
        }

        // 2. 部门文件夹
        if (role == User.Role.dept_admin || role == User.Role.employee) {
            if (folder.getDepartmentId() != null && folder.getDepartmentId().equals(deptId)) {
                return true;
            }
        }

        return false;
    }

    private String generateShareToken() {
        byte[] bytes = new byte[48];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static class ShareException extends RuntimeException {
        public ShareException(String message) {
            super(message);
        }
    }

    private HttpServletRequest getCurrentRequest() {
        try {
            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            return attrs != null ? attrs.getRequest() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private void tryLog(Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            System.err.println("[OperationLog] Failed to write log: " + e.getMessage());
        }
    }
}
