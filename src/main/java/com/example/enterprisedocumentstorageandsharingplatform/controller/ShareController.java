package com.example.enterprisedocumentstorageandsharingplatform.controller;

import com.example.enterprisedocumentstorageandsharingplatform.entity.File;
import com.example.enterprisedocumentstorageandsharingplatform.entity.Share;
import com.example.enterprisedocumentstorageandsharingplatform.entity.ShareApproval;
import com.example.enterprisedocumentstorageandsharingplatform.entity.User;
import com.example.enterprisedocumentstorageandsharingplatform.dto.ShareDTO;
import com.example.enterprisedocumentstorageandsharingplatform.repository.UserRepository;
import com.example.enterprisedocumentstorageandsharingplatform.service.ApprovalService;
import com.example.enterprisedocumentstorageandsharingplatform.service.FileService;
import com.example.enterprisedocumentstorageandsharingplatform.service.ShareService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/shares")
@RequiredArgsConstructor
public class ShareController {

    private final ShareService shareService;
    private final FileService fileService;
    private final ApprovalService approvalService;
    private final UserRepository userRepository;

    /**
     * 创建分享链接
     *
     * 部门管理员 / 超级管理员：直接生成 Share + token
     * 普通员工：写 ShareApproval（pending），等待部门管理员审批
     */
    @PostMapping
    public ResponseEntity<?> createShare(@Valid @RequestBody CreateShareRequest request) {
        try {
            User user = userRepository.findById(request.getUserId()).orElse(null);
            if (user == null) {
                return ResponseEntity.badRequest().body(Map.of("error", "用户不存在"));
            }

            boolean isEmployee = user.getRole() == User.Role.employee;

            if (!isEmployee) {
                // dept_admin / super_admin：直接生成分享
                Share share = shareService.createShare(
                        request.getUserId(),
                        request.getResourceType(),
                        request.getResourceId(),
                        request.getExpireTime(),
                        request.getPassword(),
                        request.getRemark()
                );

                Map<String, Object> result = new HashMap<>();
                result.put("id", share.getId());
                result.put("shareToken", share.getShareToken());
                result.put("shareUrl", "/share/" + share.getShareToken());
                result.put("expireTime", share.getExpireTime());
                result.put("hasPassword", share.getSharePassword() != null && !share.getSharePassword().isEmpty());

                return ResponseEntity.status(HttpStatus.CREATED).body(result);
            }

            // employee：写 ShareApproval（待审批），密码保存在申请记录中
            ShareApproval approval = new ShareApproval();
            approval.setRequesterId(request.getUserId());
            // ShareApproval 复用 Share.ResourceType（同为 file/folder 枚举值）
            approval.setResourceType(ShareApproval.ResourceType.valueOf(request.getResourceType().name()));
            approval.setResourceId(request.getResourceId());
            approval.setTargetType(request.getTargetType() != null
                    ? request.getTargetType() : ShareApproval.TargetType.all);
            approval.setTargetId(request.getTargetId());
            approval.setRemark(request.getRemark());
            // 保存员工设置的分享密码（审批通过后直接复用，无需部门管理员重新填写）
            approval.setSharePassword(request.getPassword());
            // 保存员工设置的有效期
            approval.setExpireTime(request.getExpireTime());
            ShareApproval saved = approvalService.createShareApproval(approval);

            Map<String, Object> result = new HashMap<>();
            result.put("approvalId", saved.getId());
            result.put("status", "pending");
            result.put("message", "分享申请已提交，等待部门管理员审批");

            return ResponseEntity.status(HttpStatus.CREATED).body(result);
        } catch (ShareService.ShareException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 访问分享（验证密码并获取资源信息）
     */
    @PostMapping("/access")
    public ResponseEntity<?> accessShare(@Valid @RequestBody AccessShareRequest request) {
        try {
            Share share = shareService.validateShare(request.getShareToken(), request.getPassword());

            Map<String, Object> result = new HashMap<>();
            result.put("shareToken", share.getShareToken());
            result.put("resourceType", share.getResourceType());
            result.put("resourceId", share.getResourceId());
            result.put("remark", share.getRemark());
            result.put("expireTime", share.getExpireTime());
            result.put("hasPassword", share.getSharePassword() != null && !share.getSharePassword().isEmpty());

            return ResponseEntity.ok(result);
        } catch (ShareService.ShareException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 获取分享的资源内容（首次访问，返回基本信息）
     */
    @GetMapping("/{shareToken}")
    public ResponseEntity<?> getSharedResource(@PathVariable String shareToken) {
        try {
            // 先检查分享是否存在且有效（不验证密码）
            Share share = shareService.getShareBasicInfo(shareToken);

            Map<String, Object> result = new HashMap<>();
            result.put("shareToken", shareToken);
            result.put("hasPassword", share.getSharePassword() != null && !share.getSharePassword().isEmpty());
            result.put("remark", share.getRemark());
            result.put("expireTime", share.getExpireTime());
            result.put("resourceType", share.getResourceType().name());
            result.put("resourceId", share.getResourceId());
            result.put("isActive", share.getIsActive());

            // 检查是否过期
            if (share.getExpireTime() != null && share.getExpireTime().isBefore(LocalDateTime.now())) {
                result.put("expired", true);
            } else {
                result.put("expired", false);
            }

            return ResponseEntity.ok(result);
        } catch (ShareService.ShareException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 获取分享内容（需要密码验证）
     */
    @GetMapping("/{shareToken}/content")
    public ResponseEntity<?> getShareContent(
            @PathVariable String shareToken,
            @RequestParam(required = false) String password) {
        try {
            // 验证分享和密码
            shareService.validateShare(shareToken, password);
            File file = (File) shareService.getSharedResource(shareToken, password);

            Map<String, Object> result = new HashMap<>();
            result.put("shareToken", shareToken);
            result.put("resourceType", "file");
            result.put("resourceId", file.getId());
            result.put("name", file.getName());
            result.put("fileSize", file.getFileSize());
            result.put("mimeType", file.getMimeType());
            result.put("createdAt", file.getCreatedAt());

            return ResponseEntity.ok(result);
        } catch (ShareService.ShareException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 下载分享的文件
     */
    @GetMapping("/{shareToken}/download")
    public ResponseEntity<?> downloadSharedFile(
            @PathVariable String shareToken,
            @RequestParam(required = false) String password) {
        try {
            // 验证分享和密码
            shareService.validateShare(shareToken, password);
            File file = (File) shareService.getSharedResource(shareToken, password);

            byte[] bytes = fileService.download(file.getId());
            return ResponseEntity.ok()
                    .header("Content-Disposition", "attachment; filename*=UTF-8''" + urlEncode(file.getName()))
                    .header("Content-Length", String.valueOf(bytes.length))
                    .body(bytes);
        } catch (ShareService.ShareException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "下载失败: " + e.getMessage()));
        }
    }

    /**
     * 获取我的所有分享
     */
    @GetMapping("/my")
    public ResponseEntity<List<ShareDTO>> getMyShares(@RequestParam Integer userId) {
        return ResponseEntity.ok(shareService.getMyShares(userId));
    }

    /**
     * 获取全平台所有分享（超级管理员用）
     */
    @GetMapping("/all")
    public ResponseEntity<List<ShareDTO>> getAllShares() {
        return ResponseEntity.ok(shareService.getAllShares());
    }

    /**
     * 取消分享
     */
    @DeleteMapping("/{shareId}")
    public ResponseEntity<?> cancelShare(
            @PathVariable Integer shareId,
            @RequestParam(required = false) Integer userId) {
        try {
            if (userId != null) {
                shareService.cancelShare(shareId, userId);
            } else {
                shareService.cancelShareByAdmin(shareId);
            }
            return ResponseEntity.ok(Map.of("message", "分享已取消"));
        } catch (ShareService.ShareException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    private String urlEncode(String value) {
        try {
            return java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            return value;
        }
    }

    @Data
    public static class CreateShareRequest {
        @NotNull(message = "用户ID不能为空")
        private Integer userId;

        @NotNull(message = "资源类型不能为空")
        private Share.ResourceType resourceType;

        @NotNull(message = "资源ID不能为空")
        private Integer resourceId;

        private LocalDateTime expireTime;

        private String password;

        private String remark;

        // 仅 employee 必填：目标类型（user / department / all）
        private ShareApproval.TargetType targetType;

        // 仅 employee 必填：user / department 的具体 id
        private Integer targetId;
    }

    @Data
    public static class AccessShareRequest {
        @NotBlank(message = "分享令牌不能为空")
        private String shareToken;

        private String password;
    }
}
