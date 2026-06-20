package com.example.enterprisedocumentstorageandsharingplatform.service;

import com.example.enterprisedocumentstorageandsharingplatform.entity.*;
import com.example.enterprisedocumentstorageandsharingplatform.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ApprovalService {

    private final UploadApprovalRepository uploadApprovalRepository;
    private final ShareApprovalRepository shareApprovalRepository;
    private final OperationLogService operationLogService;
    private final FileRepository fileRepository;
    private final FileVersionService fileVersionService;
    private final ShareRepository shareRepository;
    private final ShareService shareService;
    private final FolderRepository folderRepository;
    private final UserRepository userRepository;

    @Value("${app.storage.path:./storage}")
    private String storagePath;

    // ======================== 上传审批 ========================

    @Transactional
    public UploadApproval createUploadApproval(Integer applicantId, Integer folderId, String fileName, Long fileSize) {
        UploadApproval approval = new UploadApproval();
        approval.setApplicantId(applicantId);
        approval.setFolderId(folderId);
        approval.setFileName(fileName);
        approval.setFileSize(fileSize);
        approval.setStatus(UploadApproval.Status.pending);
        return uploadApprovalRepository.save(approval);
    }

    @Transactional(readOnly = true)
    public List<UploadApproval> getPendingUploadApprovals(Integer approverId) {
        // 1. 通过 approverId 拿到部门管理员所在的 departmentId
        Integer deptId = userRepository.findById(approverId)
                .map(User::getDepartmentId)
                .orElse(null);
        System.out.println("[DEBUG getPendingUploadApprovals] approverId=" + approverId + " -> deptId=" + deptId);
        if (deptId == null) return List.of();

        // 2. 拿到该部门下的所有文件夹ID
        List<Folder> deptFolders = folderRepository.findAllFoldersByDepartmentIdAndNotPersonal(deptId);
        System.out.println("[DEBUG getPendingUploadApprovals] deptId=" + deptId + " -> folderCount=" + deptFolders.size());
        if (deptFolders.isEmpty()) return List.of();
        List<Integer> folderIds = deptFolders.stream().map(Folder::getId).toList();
        System.out.println("[DEBUG getPendingUploadApprovals] folderIds=" + folderIds);

        // 3. 查询这些文件夹的待审批上传记录
        List<UploadApproval> result = uploadApprovalRepository.findByStatusAndFolderIdInOrderByAppliedAtDesc(
                UploadApproval.Status.pending, folderIds);
        System.out.println("[DEBUG getPendingUploadApprovals] found " + result.size() + " pending approvals");
        return result;
    }

    @Transactional(readOnly = true)
    public List<UploadApproval> getMyUploadApprovals(Integer applicantId) {
        return uploadApprovalRepository.findByApplicantIdOrderByAppliedAtDesc(applicantId);
    }

    @Transactional(readOnly = true)
    public List<UploadApproval> getUploadApprovalHistoryByDepartment(Integer deptId) {
        List<Folder> deptFolders = folderRepository.findAllFoldersByDepartmentIdAndNotPersonal(deptId);
        if (deptFolders.isEmpty()) return List.of();
        List<Integer> folderIds = deptFolders.stream().map(Folder::getId).toList();
        return uploadApprovalRepository.findProcessedByFolderIds(folderIds);
    }

    @Transactional(readOnly = true)
    public List<ShareApproval> getShareApprovalHistoryByDepartment(Integer deptId) {
        return shareApprovalRepository.findProcessedByDepartment(deptId);
    }

    @Transactional
    public UploadApproval approveUpload(Integer approvalId, Integer approverId, String remark) {
        UploadApproval approval = uploadApprovalRepository.findById(approvalId)
                .orElseThrow(() -> new IllegalArgumentException("审批记录不存在"));

        approval.setStatus(UploadApproval.Status.approved);
        approval.setApproverId(approverId);
        approval.setApprovedAt(LocalDateTime.now());
        approval.setApprovalRemark(remark);
        approval = uploadApprovalRepository.save(approval);

        // === 闭环：把暂存文件挪到正式位置 + 落库 File + FileVersion ===
        if (approval.getTempStoragePath() != null) {
            try {
                Path tempPath = Paths.get(approval.getTempStoragePath());
                if (Files.exists(tempPath)) {
                    Integer folderId = approval.getFolderId();
                    Path targetDir = Paths.get(storagePath, "files", String.valueOf(folderId == null ? 0 : folderId));
                    Files.createDirectories(targetDir);
                    Path targetPath = targetDir.resolve(tempPath.getFileName());
                    Files.move(tempPath, targetPath, StandardCopyOption.REPLACE_EXISTING);

                    File file = new File();
                    file.setName(approval.getFileName());
                    file.setFolderId(folderId);
                    file.setUploadUserId(approval.getApplicantId());
                    file.setFileSize(approval.getFileSize());
                    file.setStoragePath(targetPath.toString());
                    file.setMimeType(detectMimeType(approval.getFileName()));
                    file.setWatermarkEnabled(false);
                    file.setIsDeleted(false);
                    File saved = fileRepository.save(file);

                    FileVersion version = new FileVersion();
                    version.setFileId(saved.getId());
                    version.setVersionNumber(1);
                    version.setStoragePath(targetPath.toString());
                    version.setFileSize(approval.getFileSize());
                    version.setUploadedBy(approval.getApplicantId());
                    version.setChangeDesc("审批通过入库");
                    FileVersion savedVersion = fileVersionService.save(version);

                    saved.setCurrentVersionId(savedVersion.getId());
                    fileRepository.save(saved);
                }
            } catch (IOException e) {
                throw new IllegalStateException("审批通过后入库失败: " + e.getMessage(), e);
            }
        }

        logApproval(approverId, "UPLOAD_APPROVAL", approvalId, "批准上传: " + approval.getFileName());
        return approval;
    }

    @Transactional
    public UploadApproval rejectUpload(Integer approvalId, Integer approverId, String remark) {
        UploadApproval approval = uploadApprovalRepository.findById(approvalId)
                .orElseThrow(() -> new IllegalArgumentException("审批记录不存在"));

        approval.setStatus(UploadApproval.Status.rejected);
        approval.setApproverId(approverId);
        approval.setApprovedAt(LocalDateTime.now());
        approval.setApprovalRemark(remark);
        approval = uploadApprovalRepository.save(approval);

        if (approval.getTempStoragePath() != null) {
            try {
                Path tempPath = Paths.get(approval.getTempStoragePath());
                Files.deleteIfExists(tempPath);
            } catch (IOException ignored) {}
        }

        logApproval(approverId, "UPLOAD_APPROVAL", approvalId, "拒绝上传: " + approval.getFileName());
        return approval;
    }

    // ======================== 分享审批 ========================

    @Transactional
    public ShareApproval createShareApproval(ShareApproval approval) {
        approval.setStatus(ShareApproval.Status.pending);
        return shareApprovalRepository.save(approval);
    }

    @Transactional(readOnly = true)
    public List<ShareApproval> getPendingShareApprovals(Integer approverId) {
        // 通过 approverId 拿到部门管理员所在的 departmentId
        Integer deptId = userRepository.findById(approverId)
                .map(User::getDepartmentId)
                .orElse(null);
        if (deptId == null) return List.of();

        // 查目标为"部门"且目标部门ID等于当前部门的待审批分享
        return shareApprovalRepository.findByStatusAndTargetTypeAndTargetIdOrderByAppliedAtDesc(
                ShareApproval.Status.pending, ShareApproval.TargetType.department, deptId);
    }

    @Transactional(readOnly = true)
    public List<ShareApproval> getMyShareApprovals(Integer requesterId) {
        return shareApprovalRepository.findByRequesterIdOrderByAppliedAtDesc(requesterId);
    }

    @Transactional
    public ShareApproval approveShare(Integer approvalId, Integer approverId, String remark) {
        ShareApproval approval = shareApprovalRepository.findById(approvalId)
                .orElseThrow(() -> new IllegalArgumentException("审批记录不存在"));

        approval.setStatus(ShareApproval.Status.approved);
        approval.setApproverId(approverId);
        approval.setApprovedAt(LocalDateTime.now());
        approval.setApprovalRemark(remark);
        approval = shareApprovalRepository.save(approval);

        // === 闭环：审批通过后生成真正的 Share 记录 ===
        try {
            Share share = shareService.createShareForApproval(
                    approval.getRequesterId(),
                    Share.ResourceType.valueOf(approval.getResourceType().name()),
                    approval.getResourceId(),
                    approval.getExpireTime(),
                    approval.getSharePassword(),
                    approval.getRemark(),
                    Share.TargetType.valueOf(approval.getTargetType().name()),
                    approval.getTargetId()
            );
            approval.setGeneratedShareId(share.getId());
            shareApprovalRepository.save(approval);
        } catch (Exception e) {
            throw new IllegalStateException("审批通过后生成分享链接失败: " + e.getMessage(), e);
        }

        logApproval(approverId, "SHARE_APPROVAL", approvalId, "批准分享: " + approval.getResourceId());
        return approval;
    }

    @Transactional
    public ShareApproval rejectShare(Integer approvalId, Integer approverId, String remark) {
        ShareApproval approval = shareApprovalRepository.findById(approvalId)
                .orElseThrow(() -> new IllegalArgumentException("审批记录不存在"));

        approval.setStatus(ShareApproval.Status.rejected);
        approval.setApproverId(approverId);
        approval.setApprovedAt(LocalDateTime.now());
        approval.setApprovalRemark(remark);
        approval = shareApprovalRepository.save(approval);

        logApproval(approverId, "SHARE_APPROVAL", approvalId, "拒绝分享: " + approval.getResourceId());
        return approval;
    }

    // ======================== 内部工具 ========================

    private void logApproval(Integer userId, String type, Integer targetId, String detail) {
        if (userId == null || userId <= 0) return;
        try {
            operationLogService.logSuccess(userId, type, "APPROVAL", targetId, detail, null);
        } catch (Exception e) {
            System.err.println("审批日志记录失败: " + e.getMessage());
        }
    }

    private String detectMimeType(String name) {
        if (name == null) return "application/octet-stream";
        String n = name.toLowerCase();
        if (n.endsWith(".txt")) return "text/plain";
        if (n.endsWith(".pdf")) return "application/pdf";
        if (n.endsWith(".docx")) return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        if (n.endsWith(".doc")) return "application/msword";
        if (n.endsWith(".xlsx")) return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        if (n.endsWith(".xls")) return "application/vnd.ms-excel";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".gif")) return "image/gif";
        if (n.endsWith(".zip")) return "application/zip";
        return "application/octet-stream";
    }
}
