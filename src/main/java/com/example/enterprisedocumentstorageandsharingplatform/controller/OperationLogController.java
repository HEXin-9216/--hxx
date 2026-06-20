package com.example.enterprisedocumentstorageandsharingplatform.controller;

import com.example.enterprisedocumentstorageandsharingplatform.entity.OperationLog;
import com.example.enterprisedocumentstorageandsharingplatform.entity.User;
import com.example.enterprisedocumentstorageandsharingplatform.repository.UserRepository;
import com.example.enterprisedocumentstorageandsharingplatform.service.OperationLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@RestController
@RequestMapping("/api/logs")
@RequiredArgsConstructor
public class OperationLogController {

    private final OperationLogService operationLogService;
    private final UserRepository userRepository;

    @GetMapping
    public ResponseEntity<Map<String, Object>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String operationType,
            @RequestParam(required = false) Integer userId,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String keyword) {

        LocalDateTime start = parseDate(startDate);
        LocalDateTime end = parseDate(endDate);

        Page<OperationLog> logPage = operationLogService.findByFilters(
                category, operationType, userId, start, end, keyword, page, size);

        List<Map<String, Object>> items = logPage.getContent().stream()
                .map(this::toMap)
                .toList();

        Map<String, Object> response = new HashMap<>();
        response.put("items", items);
        response.put("total", logPage.getTotalElements());
        response.put("pages", logPage.getTotalPages());
        response.put("currentPage", page);
        response.put("pageSize", size);

        return ResponseEntity.ok(response);
    }

    @GetMapping("/login-logs")
    public ResponseEntity<Map<String, Object>> loginLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Page<OperationLog> logPage = operationLogService.findLoginLogs(page, size);
        List<Map<String, Object>> items = logPage.getContent().stream().map(this::toMap).toList();

        Map<String, Object> response = new HashMap<>();
        response.put("items", items);
        response.put("total", logPage.getTotalElements());
        response.put("pages", logPage.getTotalPages());
        return ResponseEntity.ok(response);
    }

    @GetMapping("/file-logs")
    public ResponseEntity<Map<String, Object>> fileLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String operationType,
            @RequestParam(required = false) Integer userId,
            @RequestParam(required = false) String keyword) {

        Page<OperationLog> logPage = operationLogService.findByFilters(
                "FILE", operationType, userId, null, null, keyword, page, size);

        List<Map<String, Object>> items = logPage.getContent().stream().map(this::toMap).toList();

        Map<String, Object> response = new HashMap<>();
        response.put("items", items);
        response.put("total", logPage.getTotalElements());
        response.put("pages", logPage.getTotalPages());
        return ResponseEntity.ok(response);
    }

    @GetMapping("/permission-logs")
    public ResponseEntity<Map<String, Object>> permissionLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String operationType,
            @RequestParam(required = false) Integer userId) {

        Page<OperationLog> logPage = operationLogService.findByFilters(
                "PERMISSION", operationType, userId, null, null, null, page, size);

        List<Map<String, Object>> items = logPage.getContent().stream().map(this::toMap).toList();

        Map<String, Object> response = new HashMap<>();
        response.put("items", items);
        response.put("total", logPage.getTotalElements());
        response.put("pages", logPage.getTotalPages());
        return ResponseEntity.ok(response);
    }

    @GetMapping("/anomaly-logs")
    public ResponseEntity<Map<String, Object>> anomalyLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Page<OperationLog> logPage = operationLogService.findAnomalyLogs(page, size);
        List<Map<String, Object>> items = logPage.getContent().stream().map(this::toMap).toList();

        Map<String, Object> response = new HashMap<>();
        response.put("items", items);
        response.put("total", logPage.getTotalElements());
        response.put("pages", logPage.getTotalPages());
        return ResponseEntity.ok(response);
    }

    @GetMapping("/statistics")
    public ResponseEntity<Map<String, Object>> statistics() {
        return ResponseEntity.ok(operationLogService.getStatistics());
    }

    @GetMapping("/chart-data")
    public ResponseEntity<Map<String, Object>> chartData(
            @RequestParam(required = false, defaultValue = "7") int days) {
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("trend", operationLogService.getDailyLogTrend(days));
        result.put("typeDistribution", operationLogService.getOperationTypeDistribution());
        result.put("anomalyDistribution", operationLogService.getAnomalyTypeDistribution());
        return ResponseEntity.ok(result);
    }

    @GetMapping("/users")
    public ResponseEntity<List<Map<String, Object>>> allUsers() {
        List<User> users = userRepository.findAll();
        List<Map<String, Object>> result = users.stream()
                .map(u -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("id", u.getId());
                    m.put("username", u.getUsername());
                    m.put("realName", u.getRealName());
                    m.put("role", u.getRole() != null ? u.getRole().name() : "");
                    m.put("departmentId", u.getDepartmentId());
                    return m;
                })
                .toList();
        return ResponseEntity.ok(result);
    }

    @GetMapping("/export")
    public ResponseEntity<?> exportLogs(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String operationType,
            @RequestParam(required = false) Integer userId,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "csv") String format,
            HttpSession session) {

        LocalDateTime start = parseDate(startDate);
        LocalDateTime end = parseDate(endDate);

        Page<OperationLog> logPage = operationLogService.findByFilters(
                category, operationType, userId, start, end, keyword, 0, 10000);

        if ("csv".equalsIgnoreCase(format)) {
            StringBuilder csv = new StringBuilder();
            csv.append("\uFEFF"); // BOM for UTF-8
            csv.append("时间,用户名,真实姓名,部门,操作类型,目标对象,详情,IP地址,状态\n");

            DateTimeFormatter dtf = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

            for (OperationLog log : logPage.getContent()) {
                String userName = "", realName = "", deptName = "";
                if (log.getUserId() != null) {
                    Optional<User> u = userRepository.findById(log.getUserId());
                    if (u.isPresent()) {
                        userName = escapeCsv(u.get().getUsername());
                        realName = escapeCsv(u.get().getRealName());
                    }
                }
                csv.append(OperationLogService.formatTime(log.getCreatedAt())).append(",");
                csv.append(userName).append(",");
                csv.append(realName).append(",");
                csv.append(deptName).append(",");
                csv.append(escapeCsv(log.getOperationType())).append(",");
                csv.append(escapeCsv(log.getTargetType())).append(",");
                csv.append(escapeCsv(log.getDetail())).append(",");
                csv.append(escapeCsv(log.getIpAddress())).append(",");
                csv.append(escapeCsv(log.getResult())).append("\n");
            }

            String filename = "logs_export_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + ".csv";
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + filename)
                    .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                    .body(csv.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }

        return ResponseEntity.badRequest().body(Map.of("error", "不支持的导出格式"));
    }

    // Manual logging endpoint (used by other services via injected service)
    @PostMapping
    public ResponseEntity<Map<String, Object>> createLog(
            @RequestParam Integer userId,
            @RequestParam String operationType,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) Integer targetId,
            @RequestParam(required = false) String detail,
            @RequestParam(required = false, defaultValue = "SUCCESS") String result,
            HttpServletRequest request) {

        OperationLog log = operationLogService.log(userId, operationType, targetType, targetId, detail, result, request);
        return ResponseEntity.ok(Map.of("id", log.getId(), "message", "日志记录成功"));
    }

    // Public access: record failed login attempts (no session required)
    @PostMapping("/public/login-failure")
    public ResponseEntity<Void> recordLoginFailure(
            @RequestParam(required = false) Integer userId,
            @RequestParam String reason,
            HttpServletRequest request) {
        operationLogService.logFailure(userId, OperationLogService.TYPE_LOGIN_FAILED,
                "USER", userId, "登录失败: " + reason, request);
        return ResponseEntity.ok().build();
    }

    private Map<String, Object> toMap(OperationLog log) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", log.getId());
        map.put("userId", log.getUserId());
        map.put("operationType", log.getOperationType());
        map.put("targetType", log.getTargetType());
        map.put("targetId", log.getTargetId());
        map.put("detail", log.getDetail());
        map.put("ipAddress", log.getIpAddress());
        map.put("userAgent", log.getUserAgent());
        map.put("result", log.getResult());
        map.put("createdAt", log.getCreatedAt());
        map.put("createdAtStr", OperationLogService.formatTime(log.getCreatedAt()));

        // Resolve user info
        String userName = "", realName = "", deptName = "";
        if (log.getUserId() != null) {
            Optional<User> u = userRepository.findById(log.getUserId());
            if (u.isPresent()) {
                userName = u.get().getUsername() != null ? u.get().getUsername() : "";
                realName = u.get().getRealName() != null ? u.get().getRealName() : "";
            }
        }
        map.put("userName", userName);
        map.put("realName", realName);
        map.put("deptName", deptName);

        // Operation type display name
        map.put("operationTypeName", getTypeDisplayName(log.getOperationType()));

        // Category
        map.put("category", OperationLogService.getCategoryOfType(log.getOperationType()));

        return map;
    }

    private String getTypeDisplayName(String type) {
        if (type == null) return "未知";
        return switch (type) {
            case OperationLogService.TYPE_LOGIN -> "登录";
            case OperationLogService.TYPE_LOGOUT -> "登出";
            case OperationLogService.TYPE_LOGIN_FAILED -> "登录失败";
            case OperationLogService.TYPE_LOGIN_LOCKED -> "账号锁定";
            case OperationLogService.TYPE_FILE_UPLOAD -> "上传文件";
            case OperationLogService.TYPE_FILE_DOWNLOAD -> "下载文件";
            case OperationLogService.TYPE_FILE_PREVIEW -> "预览文件";
            case OperationLogService.TYPE_FILE_DELETE -> "删除文件";
            case OperationLogService.TYPE_FILE_SHARE -> "分享文件";
            case OperationLogService.TYPE_FILE_SHARE_CANCEL -> "取消分享";
            case OperationLogService.TYPE_FOLDER_CREATE -> "创建文件夹";
            case OperationLogService.TYPE_FOLDER_DELETE -> "删除文件夹";
            case OperationLogService.TYPE_PERMISSION_CHANGE -> "权限变更";
            case OperationLogService.TYPE_USER_CREATE -> "创建用户";
            case OperationLogService.TYPE_USER_UPDATE -> "更新用户";
            case OperationLogService.TYPE_USER_DELETE -> "删除用户";
            case OperationLogService.TYPE_USER_UNLOCK -> "解锁用户";
            case OperationLogService.TYPE_PASSWORD_CHANGE -> "修改密码";
            case OperationLogService.TYPE_DEPT_CREATE -> "创建部门";
            case OperationLogService.TYPE_DEPT_UPDATE -> "更新部门";
            case OperationLogService.TYPE_DEPT_DELETE -> "删除部门";
            case OperationLogService.TYPE_RECYCLE_RESTORE -> "恢复文件";
            case OperationLogService.TYPE_RECYCLE_PURGE -> "彻底删除";
            case OperationLogService.TYPE_FILE_RENAME -> "重命名文件";
            case OperationLogService.TYPE_FILE_ROLLBACK -> "版本回滚";
            default -> type;
        };
    }

    private LocalDateTime parseDate(String dateStr) {
        if (dateStr == null || dateStr.isEmpty()) return null;
        try {
            return LocalDateTime.parse(dateStr + " 00:00:00", DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        } catch (Exception e) {
            try {
                return LocalDateTime.parse(dateStr, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            } catch (Exception e2) {
                return null;
            }
        }
    }

    private String escapeCsv(String value) {
        if (value == null) return "";
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
