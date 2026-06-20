package com.example.enterprisedocumentstorageandsharingplatform.controller;

import com.example.enterprisedocumentstorageandsharingplatform.entity.ShareApproval;
import com.example.enterprisedocumentstorageandsharingplatform.entity.UploadApproval;
import com.example.enterprisedocumentstorageandsharingplatform.repository.FileRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.ShareApprovalRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.UploadApprovalRepository;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 员工端 API 集合
 *
 * - GET  /api/files/approvals/my-uploads?userId=X
 *   列出某员工发起的所有上传审批（含历史）
 *
 * - GET  /api/shares/approvals/my?userId=X
 *   列出某员工发起的所有共享申请（含 pending/approved/rejected）
 *
 * - DELETE /api/shares/approvals/{id}?userId=X
 *   员工撤回自己的 pending 共享申请
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class EmployeeApiController {

    private final UploadApprovalRepository uploadApprovalRepository;
    private final ShareApprovalRepository shareApprovalRepository;
    private final FileRepository fileRepository;

    @GetMapping("/files/approvals/my-uploads")
    public ResponseEntity<?> myUploads(@RequestParam(required = false) Integer userId,
                                       HttpSession session) {
        Integer sessionUserId = (Integer) session.getAttribute("userId");
        if (sessionUserId == null) {
            return ResponseEntity.status(401).body(Map.of("error", "请先登录"));
        }
        Integer effectiveUserId = userId != null ? userId : sessionUserId;

        List<UploadApproval> all = uploadApprovalRepository.findByApplicantIdOrderByAppliedAtDesc(effectiveUserId);

        List<Map<String, Object>> result = new ArrayList<>();
        for (UploadApproval ua : all) {
            Map<String, Object> m = new HashMap<>();
            m.put("id", ua.getId());
            m.put("type", "upload");
            m.put("applicantId", ua.getApplicantId());
            m.put("resourceType", "file");
            m.put("fileName", ua.getFileName());
            m.put("folderId", ua.getFolderId());
            m.put("fileSize", ua.getFileSize());
            m.put("targetType", "department");
            m.put("appliedAt", ua.getAppliedAt());
            m.put("approvedAt", ua.getApprovedAt());
            m.put("status", ua.getStatus() != null ? ua.getStatus().name() : null);
            m.put("remark", ua.getApprovalRemark());
            result.add(m);
        }
        return ResponseEntity.ok(result);
    }

    @GetMapping("/shares/approvals/my")
    public ResponseEntity<?> myShareApplications(@RequestParam(required = false) Integer userId,
                                                  HttpSession session) {
        Integer sessionUserId = (Integer) session.getAttribute("userId");
        if (sessionUserId == null) {
            return ResponseEntity.status(401).body(Map.of("error", "请先登录"));
        }
        Integer effectiveUserId = userId != null ? userId : sessionUserId;

        List<ShareApproval> all = shareApprovalRepository.findByRequesterIdOrderByAppliedAtDesc(effectiveUserId);

        List<Map<String, Object>> result = new ArrayList<>();
        for (ShareApproval sa : all) {
            Map<String, Object> m = new HashMap<>();
            m.put("id", sa.getId());
            m.put("type", "share");
            m.put("requesterId", sa.getRequesterId());
            m.put("resourceType", sa.getResourceType() != null ? sa.getResourceType().name() : null);
            m.put("resourceId", sa.getResourceId());
            m.put("resourceName", lookupResourceName(sa));
            m.put("targetType", sa.getTargetType() != null ? sa.getTargetType().name() : null);
            m.put("targetId", sa.getTargetId());
            m.put("remark", sa.getRemark());
            m.put("status", sa.getStatus() != null ? sa.getStatus().name() : null);
            m.put("approvalRemark", sa.getApprovalRemark());
            m.put("approverId", sa.getApproverId());
            m.put("appliedAt", sa.getAppliedAt());
            m.put("approvedAt", sa.getApprovedAt());
            result.add(m);
        }
        return ResponseEntity.ok(result);
    }

    @DeleteMapping("/shares/approvals/{id}")
    @Transactional
    public ResponseEntity<?> cancelShareApplication(@PathVariable Integer id,
                                                     @RequestParam(required = false) Integer userId,
                                                     HttpSession session) {
        Integer sessionUserId = (Integer) session.getAttribute("userId");
        if (sessionUserId == null) {
            return ResponseEntity.status(401).body(Map.of("error", "请先登录"));
        }
        Integer effectiveUserId = userId != null ? userId : sessionUserId;

        Optional<ShareApproval> opt = shareApprovalRepository.findById(id);
        if (opt.isEmpty()) {
            return ResponseEntity.status(404).body(Map.of("error", "申请不存在"));
        }
        ShareApproval sa = opt.get();
        if (!sa.getRequesterId().equals(effectiveUserId)) {
            return ResponseEntity.status(403).body(Map.of("error", "无权撤回此申请"));
        }
        if (sa.getStatus() != ShareApproval.Status.pending) {
            return ResponseEntity.badRequest().body(Map.of("error", "只能撤回待审批的申请"));
        }
        shareApprovalRepository.delete(sa);
        return ResponseEntity.ok(Map.of("message", "已撤回"));
    }

    private String lookupResourceName(ShareApproval sa) {
        if (sa.getResourceId() == null) return "";
        if (sa.getResourceType() == ShareApproval.ResourceType.file) {
            return fileRepository.findById(sa.getResourceId())
                    .map(f -> f.getName())
                    .orElse("");
        }
        return "";
    }
}
