package com.example.enterprisedocumentstorageandsharingplatform;

import com.example.enterprisedocumentstorageandsharingplatform.entity.*;
import com.example.enterprisedocumentstorageandsharingplatform.repository.*;
import com.example.enterprisedocumentstorageandsharingplatform.service.ApprovalService;
import com.example.enterprisedocumentstorageandsharingplatform.service.FileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class ApprovalFlowE2ETest {

    @Autowired private FileService fileService;
    @Autowired private ApprovalService approvalService;
    @Autowired private FolderRepository folderRepository;
    @Autowired private FileRepository fileRepository;
    @Autowired private FileVersionRepository fileVersionRepository;
    @Autowired private UploadApprovalRepository uploadApprovalRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private DepartmentRepository departmentRepository;

    @Value("${app.storage.path:./storage}")
    private String storagePath;

    private Folder ensureApprovalFolder() {
        return folderRepository.findAll().stream()
                .filter(f -> Boolean.TRUE.equals(f.getRequiresUploadApproval()))
                .findFirst()
                .orElseGet(() -> {
                    Department dept = departmentRepository.findAll().stream()
                            .findFirst()
                            .orElseGet(() -> {
                                Department d = new Department();
                                d.setName("测试部");
                                return departmentRepository.save(d);
                            });
                    Folder f = new Folder();
                    f.setName("需审批的目录");
                    f.setDepartmentId(dept.getId());
                    f.setRequiresUploadApproval(true);
                    return folderRepository.save(f);
                });
    }

    @Test
    @Transactional
    void testApproveUploadEndToEnd() throws Exception {
        Folder folder = ensureApprovalFolder();
        User applicant = userRepository.findAll().stream()
                .filter(u -> u.getRole() == User.Role.employee)
                .findFirst().orElseThrow();
        User approver = userRepository.findAll().stream()
                .filter(u -> u.getRole() == User.Role.dept_admin)
                .findFirst().orElseThrow();

        Path tmp = Files.createTempFile("upload-", ".txt");
        Files.writeString(tmp, "hello approval " + System.currentTimeMillis());

        MockMultipartFile mp = new MockMultipartFile(
                "file", "审批测试.txt", "text/plain", Files.readAllBytes(tmp));
        FileService.UploadResult result = fileService.upload(mp, folder.getId(), applicant.getId());
        Files.deleteIfExists(tmp);

        System.out.println("=== Upload result ===");
        System.out.println("fileId=" + result.getFileId() + " approvalId=" + result.getApprovalId()
                + " requires=" + result.isRequiresApproval() + " msg=" + result.getMessage());

        assertTrue(result.isRequiresApproval(), "应当需要审批");
        assertNotNull(result.getApprovalId(), "应当返回 approvalId");
        assertNull(result.getFileId(), "未审批时 fileId 应为 null");

        List<com.example.enterprisedocumentstorageandsharingplatform.entity.File> beforeApprove = fileRepository.findAll();
        boolean fileExistsBefore = beforeApprove.stream()
                .anyMatch(f -> "审批测试.txt".equals(f.getName()) && f.getUploadUserId().equals(applicant.getId()));
        assertFalse(fileExistsBefore, "审批前 File 表不该有记录");

        UploadApproval approved = approvalService.approveUpload(
                result.getApprovalId(), approver.getId(), "OK 通过");
        assertEquals(UploadApproval.Status.approved, approved.getStatus());

        List<com.example.enterprisedocumentstorageandsharingplatform.entity.File> afterApprove = fileRepository.findAll();
        com.example.enterprisedocumentstorageandsharingplatform.entity.File savedFile = afterApprove.stream()
                .filter(f -> "审批测试.txt".equals(f.getName()) && f.getUploadUserId().equals(applicant.getId()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("审批后 File 表里应该有该文件"));
        System.out.println("=== Saved file ===");
        System.out.println("id=" + savedFile.getId() + " folder=" + savedFile.getFolderId()
                + " size=" + savedFile.getFileSize() + " mime=" + savedFile.getMimeType());
        assertEquals(folder.getId(), savedFile.getFolderId());
        assertNotNull(savedFile.getStoragePath());

        assertTrue(Files.exists(Paths.get(savedFile.getStoragePath())), "磁盘文件应存在");

        List<FileVersion> versions = fileVersionRepository.findByFileIdOrderByVersionNumberDesc(savedFile.getId());
        assertFalse(versions.isEmpty(), "应有版本记录");
        FileVersion v1 = versions.get(0);
        assertEquals(1, v1.getVersionNumber());
        assertEquals(applicant.getId(), v1.getUploadedBy());
        assertNotNull(savedFile.getCurrentVersionId());
        assertEquals(v1.getId(), savedFile.getCurrentVersionId());

        UploadApproval finalApproval = uploadApprovalRepository.findById(result.getApprovalId()).orElseThrow();
        assertEquals(UploadApproval.Status.approved, finalApproval.getStatus());
        assertEquals(approver.getId(), finalApproval.getApproverId());

        System.out.println("=== 审批闭环全通过 ===");
    }

    @Test
    @Transactional
    void testRejectUploadCleansUp() throws Exception {
        Folder folder = ensureApprovalFolder();
        User applicant = userRepository.findAll().stream()
                .filter(u -> u.getRole() == User.Role.employee)
                .findFirst().orElseThrow();
        User approver = userRepository.findAll().stream()
                .filter(u -> u.getRole() == User.Role.dept_admin)
                .findFirst().orElseThrow();

        Path tmp = Files.createTempFile("upload-", ".txt");
        Files.writeString(tmp, "reject me");
        MockMultipartFile mp = new MockMultipartFile(
                "file", "拒绝测试.txt", "text/plain", Files.readAllBytes(tmp));
        FileService.UploadResult result = fileService.upload(mp, folder.getId(), applicant.getId());
        Files.deleteIfExists(tmp);

        assertTrue(result.isRequiresApproval());
        Integer approvalId = result.getApprovalId();

        UploadApproval rejected = approvalService.rejectUpload(approvalId, approver.getId(), "NO");
        assertEquals(UploadApproval.Status.rejected, rejected.getStatus());

        UploadApproval reloaded = uploadApprovalRepository.findById(approvalId).orElseThrow();
        if (reloaded.getTempStoragePath() != null) {
            assertFalse(Files.exists(Paths.get(reloaded.getTempStoragePath())),
                    "拒绝后暂存文件应被删除");
        }

        boolean hasFile = fileRepository.findAll().stream()
                .anyMatch(f -> "拒绝测试.txt".equals(f.getName()) && f.getUploadUserId().equals(applicant.getId()));
        assertFalse(hasFile, "拒绝后不该落库 File");
    }
}
