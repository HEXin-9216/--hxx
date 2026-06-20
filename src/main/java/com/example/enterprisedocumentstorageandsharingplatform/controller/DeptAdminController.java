package com.example.enterprisedocumentstorageandsharingplatform.controller;

import com.example.enterprisedocumentstorageandsharingplatform.entity.*;
import com.example.enterprisedocumentstorageandsharingplatform.repository.UserRepository;
import com.example.enterprisedocumentstorageandsharingplatform.service.*;
import com.example.enterprisedocumentstorageandsharingplatform.util.AuthUtils;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/dept-admin")
@RequiredArgsConstructor
public class DeptAdminController {

    private final ApprovalService approvalService;
    private final UserService userService;
    private final FileService fileService;
    private final UserRepository userRepository;

    // ======================== 首页 ====================
    @GetMapping("/index")
    public String index(Model model, HttpServletRequest request) {
        requireRole(User.Role.dept_admin);
        Integer userId = getCurrentUserId(request);
        model.addAttribute("userId", userId);
        return "dept-admin/index";
    }

    @GetMapping("/files")
    public String files() {
        requireRole(User.Role.dept_admin);
        return "dept-admin/files";
    }

    @GetMapping("/users")
    public String users() {
        requireRole(User.Role.dept_admin);
        return "dept-admin/users";
    }

    @GetMapping("/shares")
    public String shares() {
        requireRole(User.Role.dept_admin);
        return "dept-admin/shares";
    }

    @GetMapping("/recycle-bin")
    public String recycleBin() {
        requireRole(User.Role.dept_admin);
        return "dept-admin/recycle-bin";
    }

    @GetMapping("/profile")
    public String profile() {
        requireRole(User.Role.dept_admin);
        return "dept-admin/profile";
    }

    // ======================== 审批管理 ====================
    @GetMapping("/approvals")
    public String approvals(Model model, HttpServletRequest request) {
        requireRole(User.Role.dept_admin);
        Integer userId = getCurrentUserId(request);
        model.addAttribute("pendingUploads", approvalService.getPendingUploadApprovals(userId));
        model.addAttribute("pendingShares", approvalService.getPendingShareApprovals(userId));
        return "dept-admin/approvals";
    }

    // ======================== 审批管理 API ========================
    @GetMapping("/api/approvals/uploads")
    @ResponseBody
    public List<UploadApproval> getPendingUploads(HttpServletRequest request) {
        requireRole(User.Role.dept_admin);
        Integer approverId = getCurrentUserId(request);
        return approvalService.getPendingUploadApprovals(approverId);
    }

    @GetMapping("/api/approvals/shares")
    @ResponseBody
    public List<ShareApproval> getPendingShares(HttpServletRequest request) {
        requireRole(User.Role.dept_admin);
        Integer approverId = getCurrentUserId(request);
        return approvalService.getPendingShareApprovals(approverId);
    }

    @GetMapping("/api/approvals/uploads/history")
    @ResponseBody
    public List<UploadApproval> getUploadHistory(HttpServletRequest request) {
        requireRole(User.Role.dept_admin);
        Integer userId = getCurrentUserId(request);
        Integer deptId = userRepository.findById(userId).map(User::getDepartmentId).orElse(null);
        if (deptId == null) return List.of();
        return approvalService.getUploadApprovalHistoryByDepartment(deptId);
    }

    @GetMapping("/api/approvals/shares/history")
    @ResponseBody
    public List<ShareApproval> getShareHistory(HttpServletRequest request) {
        requireRole(User.Role.dept_admin);
        Integer userId = getCurrentUserId(request);
        Integer deptId = userRepository.findById(userId).map(User::getDepartmentId).orElse(null);
        if (deptId == null) return List.of();
        return approvalService.getShareApprovalHistoryByDepartment(deptId);
    }

    @PostMapping("/api/approvals/uploads/{id}/approve")
    @ResponseBody
    public ResponseEntity<?> approveUpload(@PathVariable Integer id,
                                           @RequestBody Map<String, String> req,
                                           HttpServletRequest request) {
        String remark = req.getOrDefault("remark", "");
        UploadApproval result = approvalService.approveUpload(id, getCurrentUserId(request), remark);
        return ResponseEntity.ok(result);
    }

    @PostMapping("/api/approvals/uploads/{id}/reject")
    @ResponseBody
    public ResponseEntity<?> rejectUpload(@PathVariable Integer id,
                                          @RequestBody Map<String, String> req,
                                          HttpServletRequest request) {
        String remark = req.getOrDefault("remark", "");
        UploadApproval result = approvalService.rejectUpload(id, getCurrentUserId(request), remark);
        return ResponseEntity.ok(result);
    }

    @PostMapping("/api/approvals/shares/{id}/approve")
    @ResponseBody
    public ResponseEntity<?> approveShare(@PathVariable Integer id,
                                          @RequestBody Map<String, String> req,
                                          HttpServletRequest request) {
        String remark = req.getOrDefault("remark", "");
        ShareApproval result = approvalService.approveShare(id, getCurrentUserId(request), remark);
        return ResponseEntity.ok(result);
    }

    @PostMapping("/api/approvals/shares/{id}/reject")
    @ResponseBody
    public ResponseEntity<?> rejectShare(@PathVariable Integer id,
                                         @RequestBody Map<String, String> req,
                                         HttpServletRequest request) {
        String remark = req.getOrDefault("remark", "");
        ShareApproval result = approvalService.rejectShare(id, getCurrentUserId(request), remark);
        return ResponseEntity.ok(result);
    }

    private Integer getCurrentUserId(HttpServletRequest request) {
        if (request == null) return null;
        Object userId = request.getSession().getAttribute("userId");
        if (userId instanceof Integer) return (Integer) userId;
        if (userId instanceof Long) return ((Long) userId).intValue();
        return null;
    }

    private void requireRole(User.Role requiredRole) {
        User.Role currentRole = AuthUtils.getCurrentUserRole();
        if (currentRole != requiredRole) {
            throw new SecurityException("权限不足：需要 " + requiredRole + " 角色");
        }
    }
}
