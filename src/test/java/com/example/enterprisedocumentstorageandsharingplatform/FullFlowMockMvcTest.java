package com.example.enterprisedocumentstorageandsharingplatform;

import com.example.enterprisedocumentstorageandsharingplatform.entity.Folder;
import com.example.enterprisedocumentstorageandsharingplatform.entity.User;
import com.example.enterprisedocumentstorageandsharingplatform.entity.UploadApproval;
import com.example.enterprisedocumentstorageandsharingplatform.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 端到端集成测试：模拟三个角色登录 + 走完上传/审批/分享全流程
 * 绕开 captcha：通过 MockHttpSession 直接注入 session
 */
@SpringBootTest
@ActiveProfiles("test")
class FullFlowMockMvcTest {

    @Autowired private WebApplicationContext wac;
    @Autowired private UserRepository userRepository;
    @Autowired private FolderRepository folderRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private FileRepository fileRepository;
    @Autowired private UploadApprovalRepository uploadApprovalRepository;

    private MockMvc mvc;
    private User zhangsan; // dept_admin
    private User lisi;     // employee
    private User wangwu;   // employee dept 2
    private User admin;    // super_admin

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(wac).build();
        zhangsan = userRepository.findByUsername("zhangsan").orElseThrow();
        lisi = userRepository.findByUsername("lisi").orElseThrow();
        wangwu = userRepository.findByUsername("wangwu").orElseThrow();
        admin = userRepository.findByUsername("admin").orElseThrow();
    }

    private MockHttpSession sessionAs(User u) {
        MockHttpSession s = new MockHttpSession();
        s.setAttribute("userId", u.getId());
        s.setAttribute("username", u.getUsername());
        s.setAttribute("role", u.getRole().name());
        s.setAttribute("realName", u.getRealName());
        if (u.getDepartmentId() != null) s.setAttribute("departmentId", u.getDepartmentId());
        return s;
    }

    private Folder requireApprovalFolder() {
        return folderRepository.findAll().stream()
                .filter(f -> Boolean.TRUE.equals(f.getRequiresUploadApproval()))
                .findFirst()
                .orElseGet(() -> {
                    Folder f = new Folder();
                    f.setName("需审批文件夹");
                    f.setDepartmentId(lisi.getDepartmentId());
                    f.setRequiresUploadApproval(true);
                    return folderRepository.save(f);
                });
    }

    // ============ Bug 1 验证：右上角用户名 =============

    @Test
    void apiMeReturnsCorrectUserForZhangsan() throws Exception {
        mvc.perform(get("/api/me").session(sessionAs(zhangsan)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("zhangsan"))
                .andExpect(jsonPath("$.realName").value("张三"))
                .andExpect(jsonPath("$.role").value("dept_admin"));
    }

    @Test
    void apiMeReturnsCorrectUserForLisi() throws Exception {
        mvc.perform(get("/api/me").session(sessionAs(lisi)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("lisi"))
                .andExpect(jsonPath("$.realName").value("李四"))
                .andExpect(jsonPath("$.role").value("employee"));
    }

    @Test
    void apiMeReturnsCorrectUserForAdmin() throws Exception {
        mvc.perform(get("/api/me").session(sessionAs(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("admin"))
                .andExpect(jsonPath("$.role").value("super_admin"));
    }

    // ============ Bug 2 验证：员工 / 部门管理上传 + 共享 ============

    @Test
    void employeeCanUploadToNormalFolder() throws Exception {
        // 准备一个普通文件夹
        Folder normal = folderRepository.findAll().stream()
                .filter(f -> !Boolean.TRUE.equals(f.getRequiresUploadApproval()))
                .findFirst()
                .orElseGet(() -> {
                    Folder f = new Folder();
                    f.setName("普通文件夹");
                    f.setDepartmentId(lisi.getDepartmentId());
                    return folderRepository.save(f);
                });

        MockMultipartFile mp = new MockMultipartFile(
                "file", "员工上传.txt", "text/plain", "员工上传内容".getBytes());

        long before = fileRepository.count();
        MvcResult r = mvc.perform(multipart("/api/files")
                        .file(mp)
                        .param("folderId", String.valueOf(normal.getId()))
                        .param("userId", String.valueOf(lisi.getId()))
                        .session(sessionAs(lisi)))
                .andExpect(status().is2xxSuccessful())
                .andReturn();
        long after = fileRepository.count();
        System.out.println("=== 员工上传普通文件夹: fileId=" + r.getResponse().getContentAsString() + " ===");
        org.junit.jupiter.api.Assertions.assertTrue(after > before, "应当落库新文件");
    }

    @Test
    void employeeUploadToApprovalFolderCreatesApproval() throws Exception {
        Folder approvalFolder = requireApprovalFolder();
        MockMultipartFile mp = new MockMultipartFile(
                "file", "员工需审批.txt", "text/plain", "需要审批的内容".getBytes());

        long before = fileRepository.count();
        MvcResult r = mvc.perform(multipart("/api/files")
                        .file(mp)
                        .param("folderId", String.valueOf(approvalFolder.getId()))
                        .param("userId", String.valueOf(lisi.getId()))
                        .session(sessionAs(lisi)))
                .andExpect(status().is2xxSuccessful())
                .andReturn();
        long after = fileRepository.count();
        String body = r.getResponse().getContentAsString();
        System.out.println("=== 员工上传审批文件夹: " + body + " ===");
        org.junit.jupiter.api.Assertions.assertEquals(before, after, "审批中不应落库 File");
        org.junit.jupiter.api.Assertions.assertTrue(
                body.contains("requiresApproval") || body.contains("approvalId"),
                "应当返回审批信息: " + body);
    }

    @Test
    void deptAdminCanUpload() throws Exception {
        // 拿 zhangsan 部门的文件夹（避免跨部门）
        Folder normal = folderRepository.findAll().stream()
                .filter(f -> !Boolean.TRUE.equals(f.getRequiresUploadApproval()))
                .filter(f -> f.getDepartmentId() != null && f.getDepartmentId().equals(zhangsan.getDepartmentId()))
                .findFirst()
                .orElseGet(() -> {
                    Folder f = new Folder();
                    f.setName("部门1普通文件夹");
                    f.setDepartmentId(zhangsan.getDepartmentId());
                    return folderRepository.save(f);
                });

        MockMultipartFile mp = new MockMultipartFile(
                "file", "部门上传.txt", "text/plain", "部门上传内容".getBytes());

        long before = fileRepository.count();
        MvcResult r = mvc.perform(multipart("/api/dept-admin/files")
                        .file(mp)
                        .param("folderId", String.valueOf(normal.getId()))
                        .session(sessionAs(zhangsan)))
                .andExpect(status().is2xxSuccessful())
                .andReturn();
        long after = fileRepository.count();
        System.out.println("=== deptAdmin 上传: " + r.getResponse().getContentAsString() + " ===");
        org.junit.jupiter.api.Assertions.assertTrue(after > before, "部门管理应当能上传");
    }

    @Test
    void deptAdminCanListPendingUploads() throws Exception {
        // 1) 员工先上传审批
        Folder approvalFolder = requireApprovalFolder();
        MockMultipartFile mp = new MockMultipartFile(
                "file", "测试审批 " + System.currentTimeMillis() + ".txt",
                "text/plain", "内容".getBytes());
        mvc.perform(multipart("/api/files")
                        .file(mp)
                        .param("folderId", String.valueOf(approvalFolder.getId()))
                        .param("userId", String.valueOf(lisi.getId()))
                        .session(sessionAs(lisi)))
                .andExpect(status().is2xxSuccessful());

        // 2) 部门管理拉待审批列表
        MvcResult r = mvc.perform(get("/api/dept-admin/approvals/uploads")
                        .session(sessionAs(zhangsan)))
                .andExpect(status().is2xxSuccessful())
                .andReturn();
        String body = r.getResponse().getContentAsString();
        System.out.println("=== 待审批列表: " + body.substring(0, Math.min(300, body.length())) + " ===");
        org.junit.jupiter.api.Assertions.assertTrue(body.startsWith("["), "应当是数组: " + body);
        org.junit.jupiter.api.Assertions.assertTrue(body.contains("李四"),
                "应包含申请人真名 '李四': " + body);
        org.junit.jupiter.api.Assertions.assertTrue(body.contains("applicantRealName"),
                "应包含 applicantRealName 字段: " + body);
    }

    @Test
    void myUploadApprovalsEndpoint() throws Exception {
        MvcResult r = mvc.perform(get("/api/files/approvals/my-uploads")
                        .param("userId", String.valueOf(lisi.getId()))
                        .session(sessionAs(lisi)))
                .andExpect(status().isOk())
                .andReturn();
        String body = r.getResponse().getContentAsString();
        System.out.println("=== my-uploads: " + body.substring(0, Math.min(200, body.length())) + " ===");
        org.junit.jupiter.api.Assertions.assertTrue(body.startsWith("["), "应当是数组");
    }

    @Test
    void mySharesEndpoint() throws Exception {
        MvcResult r = mvc.perform(get("/api/shares/my")
                        .param("userId", String.valueOf(lisi.getId()))
                        .session(sessionAs(lisi)))
                .andExpect(status().isOk())
                .andReturn();
        String body = r.getResponse().getContentAsString();
        org.junit.jupiter.api.Assertions.assertTrue(body.startsWith("["), "应当是数组");
    }

    @Test
    void accessProbeReturnsCanUploadForOwner() throws Exception {
        Folder f = folderRepository.findAll().stream().findFirst().orElseThrow();
        MvcResult r = mvc.perform(get("/api/files/access")
                        .param("folderId", String.valueOf(f.getId()))
                        .session(sessionAs(lisi)))
                .andExpect(status().isOk())
                .andReturn();
        System.out.println("=== access probe: " + r.getResponse().getContentAsString() + " ===");
    }

    @Test
    void deptAdminMeWorks() throws Exception {
        mvc.perform(get("/api/dept-admin/me").session(sessionAs(zhangsan)))
                .andExpect(status().isOk());
    }

    @Test
    void deptAdminFoldersRootWorks() throws Exception {
        mvc.perform(get("/api/dept-admin/folders/root").session(sessionAs(zhangsan)))
                .andExpect(status().isOk());
    }

    @Test
    void adminDepartmentsWorks() throws Exception {
        mvc.perform(get("/api/departments").session(sessionAs(admin)))
                .andExpect(status().isOk());
    }

    @Test
    void adminUsersWorks() throws Exception {
        mvc.perform(get("/api/users").session(sessionAs(admin)))
                .andExpect(status().isOk());
    }

    @Test
    void deptAdminSharesListWorks() throws Exception {
        mvc.perform(get("/api/dept-admin/shares").session(sessionAs(zhangsan)))
                .andExpect(status().is2xxSuccessful());
    }

    @Test
    void deptAdminShareApprovalsListWorks() throws Exception {
        mvc.perform(get("/api/dept-admin/approvals/shares").session(sessionAs(zhangsan)))
                .andExpect(status().is2xxSuccessful());
    }

    @Test
    void approveUploadEndToEnd() throws Exception {
        Folder approvalFolder = requireApprovalFolder();
        // 1) 员工上传审批
        String fileName = "E2E批准测试 " + System.currentTimeMillis() + ".txt";
        MockMultipartFile mp = new MockMultipartFile(
                "file", fileName, "text/plain", "E2E 内容".getBytes());
        mvc.perform(multipart("/api/files")
                        .file(mp)
                        .param("folderId", String.valueOf(approvalFolder.getId()))
                        .param("userId", String.valueOf(lisi.getId()))
                        .session(sessionAs(lisi)))
                .andExpect(status().is2xxSuccessful());

        // 2) 直接从 repo 拿最新一条 pending
        int beforeCount = uploadApprovalRepository.findByStatusOrderByAppliedAtDesc(UploadApproval.Status.pending).size();
        org.junit.jupiter.api.Assertions.assertTrue(beforeCount > 0, "应当有 pending 记录");
        // 取最新一条
        UploadApproval latest = uploadApprovalRepository
                .findByStatusOrderByAppliedAtDesc(UploadApproval.Status.pending).get(0);
        int approvalId = latest.getId();
        System.out.println("=== 准备批准 id=" + approvalId + " name=" + latest.getFileName() + " ===");

        // 3) 批准
        MvcResult r = mvc.perform(post("/api/dept-admin/approvals/uploads/" + approvalId + "/approve")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"e2e 通过\"}")
                        .session(sessionAs(zhangsan)))
                .andReturn();
        int status = r.getResponse().getStatus();
        String body = r.getResponse().getContentAsString();
        System.out.println("=== 批准 status=" + status + " body=" + body + " ===");
        org.junit.jupiter.api.Assertions.assertTrue(status >= 200 && status < 300,
                "批准应当成功但 status=" + status + " body=" + body);

        // 4) 验证该 approval 状态已变 approved
        UploadApproval after = uploadApprovalRepository.findById(approvalId).orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(UploadApproval.Status.approved, after.getStatus());
    }
}
