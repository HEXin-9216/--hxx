package com.example.enterprisedocumentstorageandsharingplatform.controller;

import com.example.enterprisedocumentstorageandsharingplatform.entity.Share;
import com.example.enterprisedocumentstorageandsharingplatform.entity.ShareApproval;
import com.example.enterprisedocumentstorageandsharingplatform.entity.UploadApproval;
import com.example.enterprisedocumentstorageandsharingplatform.entity.User;
import com.example.enterprisedocumentstorageandsharingplatform.repository.FileRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.FolderRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.ShareApprovalRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.ShareRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.UploadApprovalRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.UserRepository;
import com.example.enterprisedocumentstorageandsharingplatform.service.ApprovalService;
import com.example.enterprisedocumentstorageandsharingplatform.service.ShareService;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 部门管理员：共享管理 + 上传/分享审批
 *
 * 路由前缀：/api/dept-admin
 */
@RestController
@RequestMapping("/api/dept-admin")
@RequiredArgsConstructor
public class DeptShareManageController {

    private final ShareRepository shareRepository;
    private final UserRepository userRepository;
    private final ApprovalService approvalService;
    private final ShareService shareService;
    private final ShareApprovalRepository shareApprovalRepository;
    private final UploadApprovalRepository uploadApprovalRepository;
    private final FileRepository fileRepository;
    private final FolderRepository folderRepository;

    private Integer getUserId(HttpSession s) {
        Object o = s.getAttribute("userId");
        if (o instanceof Integer) return (Integer) o;
        if (o instanceof Long) return ((Long) o).intValue();
        return null;
    }

    private boolean isDeptAdmin(HttpSession s) {
        return "dept_admin".equals(s.getAttribute("role"));
    }

    private ResponseEntity<?> unauthorized() {
        return ResponseEntity.status(401).body(Map.of("error", "请先登录或无权限"));
    }

    // ======================== 本部门所有共享 ========================

    @GetMapping("/shares")
    public ResponseEntity<?> listDeptShares(HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer userId = getUserId(session);
        User me = userRepository.findById(userId).orElse(null);
        if (me == null || me.getDepartmentId() == null) return unauthorized();
        Integer deptId = me.getDepartmentId();

        List<User> deptUsers = userRepository.findByDepartmentIdAndNotSuperAdmin(deptId);
        List<Integer> userIds = deptUsers.stream().map(User::getId).toList();

        List<Share> shares = shareRepository.findAll().stream()
                .filter(s -> {
                    if (!Boolean.TRUE.equals(s.getIsActive())) return true;
                    if (s.getTargetType() == Share.TargetType.department && deptId.equals(s.getTargetId())) return true;
                    return userIds.contains(s.getCreatedBy());
                })
                .sorted((a, b) -> {
                    LocalDateTime ta = a.getExpireTime();
                    LocalDateTime tb = b.getExpireTime();
                    if (ta == null && tb == null) return 0;
                    if (ta == null) return 1;
                    if (tb == null) return -1;
                    return tb.compareTo(ta);
                })
                .toList();

        List<Map<String, Object>> result = shares.stream().map(this::toShareMap).toList();
        return ResponseEntity.ok(result);
    }

    @DeleteMapping("/shares/{id}")
    public ResponseEntity<?> cancelShare(@PathVariable Integer id, HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        try {
            shareService.cancelShareByAdmin(id);
            return ResponseEntity.ok(Map.of("message", "分享已取消"));
        } catch (ShareService.ShareException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // ======================== 分享审批 ========================

    @GetMapping("/approvals/shares")
    public ResponseEntity<?> listShareApprovals(HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer userId = getUserId(session);
        // 部门管理员看到本部门所有 pending 分享审批（按 requester 的 departmentId 过滤）
        User me = userRepository.findById(userId).orElse(null);
        if (me == null) return unauthorized();
        Integer deptId = me.getDepartmentId();
        List<User> deptUsers = userRepository.findAll().stream()
                .filter(x -> deptId.equals(x.getDepartmentId()))
                .toList();
        List<Integer> deptUserIds = deptUsers.stream().map(User::getId).toList();
        List<ShareApproval> pending = shareApprovalRepository
                .findByStatusOrderByAppliedAtDesc(ShareApproval.Status.pending).stream()
                .filter(a -> deptUserIds.contains(a.getRequesterId()))
                .toList();
        return ResponseEntity.ok(pending);
    }

    @GetMapping("/approvals/shares/history")
    public ResponseEntity<?> listShareApprovalsHistory(HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer userId = getUserId(session);
        User me = userRepository.findById(userId).orElse(null);
        if (me == null) return unauthorized();
        Integer deptId = me.getDepartmentId();
        List<User> deptUsers = userRepository.findAll().stream()
                .filter(x -> deptId.equals(x.getDepartmentId()))
                .toList();
        List<Integer> deptUserIds = deptUsers.stream().map(User::getId).toList();
        Map<Integer, User> userById = deptUsers.stream()
                .collect(java.util.stream.Collectors.toMap(User::getId, u -> u, (a, b) -> a));
        // 返回本部门所有非 pending 的分享审批（已通过/已驳回）
        List<ShareApproval> all = shareApprovalRepository.findAll().stream()
                .filter(a -> deptUserIds.contains(a.getRequesterId()) && a.getStatus() != ShareApproval.Status.pending)
                .toList();
        List<Map<String, Object>> result = all.stream().map(a -> {
            Map<String, Object> m = new java.util.HashMap<>();
            m.put("id", a.getId());
            m.put("requesterId", a.getRequesterId());
            m.put("requesterName", userById.containsKey(a.getRequesterId()) ? userById.get(a.getRequesterId()).getUsername() : "未知");
            m.put("resourceType", a.getResourceType() != null ? a.getResourceType().name() : null);
            m.put("resourceId", a.getResourceId());
            m.put("targetType", a.getTargetType() != null ? a.getTargetType().name() : null);
            m.put("targetId", a.getTargetId());
            m.put("remark", a.getRemark());
            m.put("status", a.getStatus() != null ? a.getStatus().name() : null);
            m.put("approverId", a.getApproverId());
            m.put("approverName", a.getApproverId() != null && userById.containsKey(a.getApproverId()) ? userById.get(a.getApproverId()).getUsername() : null);
            m.put("approvalRemark", a.getApprovalRemark());
            m.put("appliedAt", a.getAppliedAt());
            m.put("approvedAt", a.getApprovedAt());
            return m;
        }).toList();
        return ResponseEntity.ok(result);
    }

    @PostMapping("/approvals/shares/{id}/approve")
    public ResponseEntity<?> approveShare(@PathVariable Integer id,
                                          @RequestBody(required = false) Map<String, String> body,
                                          HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer userId = getUserId(session);
        String remark = body != null ? body.getOrDefault("remark", "") : "";
        try {
            ShareApproval approval = approvalService.approveShare(id, userId, remark);

            // 审批通过 → 使用跳过权限检查的方法替员工创建分享
            // 密码从申请记录中获取（员工在发起申请时填写的）
            Share share = shareService.createShareForApproval(
                    approval.getRequesterId(),
                    Share.ResourceType.valueOf(approval.getResourceType().name()),
                    approval.getResourceId(),
                    approval.getExpireTime(),
                    approval.getSharePassword(),
                    approval.getRemark(),
                    approval.getTargetType() != null ? Share.TargetType.valueOf(approval.getTargetType().name()) : null,
                    approval.getTargetId()
            );
            return ResponseEntity.ok(Map.of(
                    "message", "已批准并生成分享",
                    "shareId", share.getId(),
                    "shareToken", share.getShareToken(),
                    "shareUrl", "/share/" + share.getShareToken()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/approvals/shares/{id}/reject")
    public ResponseEntity<?> rejectShare(@PathVariable Integer id,
                                         @RequestBody(required = false) Map<String, String> body,
                                         HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer userId = getUserId(session);
        String remark = body != null ? body.getOrDefault("remark", "") : "";
        try {
            approvalService.rejectShare(id, userId, remark);
            return ResponseEntity.ok(Map.of("message", "已拒绝"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // ======================== 上传审批 ========================

    @GetMapping("/approvals/uploads")
    public ResponseEntity<?> listUploadApprovals(HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer userId = getUserId(session);
        User me = userRepository.findById(userId).orElse(null);
        if (me == null) return unauthorized();
        Integer deptId = me.getDepartmentId();
        List<User> deptUsers = userRepository.findAll().stream()
                .filter(x -> deptId.equals(x.getDepartmentId()))
                .toList();
        List<Integer> deptUserIds = deptUsers.stream().map(User::getId).toList();
        List<UploadApproval> pending = uploadApprovalRepository
                .findByStatusOrderByAppliedAtDesc(UploadApproval.Status.pending).stream()
                .filter(a -> deptUserIds.contains(a.getApplicantId()))
                .toList();
        // 转 Map 并填申请人真名
        java.util.Map<Integer, User> userById = deptUsers.stream()
                .collect(java.util.stream.Collectors.toMap(User::getId, u -> u, (a, b) -> a));
        List<java.util.Map<String, Object>> result = pending.stream().map(a -> {
            java.util.Map<String, Object> m = new java.util.HashMap<>();
            m.put("id", a.getId());
            m.put("applicantId", a.getApplicantId());
            User applicant = userById.get(a.getApplicantId());
            m.put("applicantRealName", applicant != null
                    ? (applicant.getRealName() != null ? applicant.getRealName() : applicant.getUsername())
                    : "未知");
            m.put("applicantUsername", applicant != null ? applicant.getUsername() : "?");
            m.put("folderId", a.getFolderId());
            m.put("fileName", a.getFileName());
            m.put("fileSize", a.getFileSize());
            m.put("appliedAt", a.getAppliedAt());
            m.put("status", a.getStatus() != null ? a.getStatus().name() : null);
            return m;
        }).toList();
        return ResponseEntity.ok(result);
    }

    @GetMapping("/approvals/uploads/history")
    public ResponseEntity<?> listUploadApprovalsHistory(HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer userId = getUserId(session);
        User me = userRepository.findById(userId).orElse(null);
        if (me == null) return unauthorized();
        Integer deptId = me.getDepartmentId();
        List<User> deptUsers = userRepository.findAll().stream()
                .filter(x -> deptId.equals(x.getDepartmentId()))
                .toList();
        List<Integer> deptUserIds = deptUsers.stream().map(User::getId).toList();
        Map<Integer, User> userById = deptUsers.stream()
                .collect(java.util.stream.Collectors.toMap(User::getId, u -> u, (a, b) -> a));
        List<UploadApproval> all = uploadApprovalRepository.findAll().stream()
                .filter(a -> deptUserIds.contains(a.getApplicantId()) && a.getStatus() != UploadApproval.Status.pending)
                .toList();
        List<Map<String, Object>> result = all.stream().map(a -> {
            Map<String, Object> m = new java.util.HashMap<>();
            m.put("id", a.getId());
            m.put("applicantId", a.getApplicantId());
            User applicant = userById.get(a.getApplicantId());
            m.put("applicantRealName", applicant != null
                    ? (applicant.getRealName() != null ? applicant.getRealName() : applicant.getUsername())
                    : "未知");
            m.put("fileName", a.getFileName());
            m.put("folderId", a.getFolderId());
            m.put("fileSize", a.getFileSize());
            m.put("status", a.getStatus() != null ? a.getStatus().name() : null);
            m.put("approverId", a.getApproverId());
            m.put("approverName", a.getApproverId() != null && userById.containsKey(a.getApproverId())
                    ? (userById.get(a.getApproverId()).getRealName() != null
                            ? userById.get(a.getApproverId()).getRealName()
                            : userById.get(a.getApproverId()).getUsername())
                    : null);
            m.put("approvalRemark", a.getApprovalRemark());
            m.put("appliedAt", a.getAppliedAt());
            m.put("approvedAt", a.getApprovedAt());
            return m;
        }).toList();
        return ResponseEntity.ok(result);
    }

    @PostMapping("/approvals/uploads/{id}/approve")
    public ResponseEntity<?> approveUpload(@PathVariable Integer id,
                                           @RequestBody(required = false) Map<String, String> body,
                                           HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer userId = getUserId(session);
        String remark = body != null ? body.getOrDefault("remark", "") : "";
        try {
            approvalService.approveUpload(id, userId, remark);
            return ResponseEntity.ok(Map.of("message", "已批准上传"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/approvals/uploads/{id}/reject")
    public ResponseEntity<?> rejectUpload(@PathVariable Integer id,
                                          @RequestBody(required = false) Map<String, String> body,
                                          HttpSession session) {
        if (!isDeptAdmin(session)) return unauthorized();
        Integer userId = getUserId(session);
        String remark = body != null ? body.getOrDefault("remark", "") : "";
        try {
            approvalService.rejectUpload(id, userId, remark);
            return ResponseEntity.ok(Map.of("message", "已拒绝"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    private Map<String, Object> toShareMap(Share share) {
        Map<String, Object> map = new java.util.HashMap<>();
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
}
