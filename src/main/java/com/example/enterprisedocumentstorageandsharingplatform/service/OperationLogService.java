package com.example.enterprisedocumentstorageandsharingplatform.service;

import com.example.enterprisedocumentstorageandsharingplatform.entity.OperationLog;
import com.example.enterprisedocumentstorageandsharingplatform.repository.OperationLogRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OperationLogService {

    private final OperationLogRepository operationLogRepository;

    // Operation type constants
    public static final String TYPE_LOGIN = "LOGIN";
    public static final String TYPE_LOGOUT = "LOGOUT";
    public static final String TYPE_LOGIN_FAILED = "LOGIN_FAILED";
    public static final String TYPE_LOGIN_LOCKED = "LOGIN_LOCKED";
    public static final String TYPE_FILE_UPLOAD = "FILE_UPLOAD";
    public static final String TYPE_FILE_DOWNLOAD = "FILE_DOWNLOAD";
    public static final String TYPE_FILE_PREVIEW = "FILE_PREVIEW";
    public static final String TYPE_FILE_DELETE = "FILE_DELETE";
    public static final String TYPE_FILE_SHARE = "FILE_SHARE";
    public static final String TYPE_FILE_SHARE_CANCEL = "FILE_SHARE_CANCEL";
    public static final String TYPE_FOLDER_CREATE = "FOLDER_CREATE";
    public static final String TYPE_FOLDER_DELETE = "FOLDER_DELETE";
    public static final String TYPE_PERMISSION_CHANGE = "PERMISSION_CHANGE";
    public static final String TYPE_USER_CREATE = "USER_CREATE";
    public static final String TYPE_USER_UPDATE = "USER_UPDATE";
    public static final String TYPE_USER_DELETE = "USER_DELETE";
    public static final String TYPE_USER_UNLOCK = "USER_UNLOCK";
    public static final String TYPE_PASSWORD_CHANGE = "PASSWORD_CHANGE";
    public static final String TYPE_DEPT_CREATE = "DEPT_CREATE";
    public static final String TYPE_DEPT_UPDATE = "DEPT_UPDATE";
    public static final String TYPE_DEPT_DELETE = "DEPT_DELETE";
    public static final String TYPE_RECYCLE_RESTORE = "RECYCLE_RESTORE";
    public static final String TYPE_RECYCLE_PURGE = "RECYCLE_PURGE";
    public static final String TYPE_FILE_RENAME = "FILE_RENAME";
    public static final String TYPE_FILE_ROLLBACK = "FILE_ROLLBACK";
    public static final String TYPE_FILE_EDIT = "FILE_EDIT";
    public static final String TYPE_FOLDER_RENAME = "FOLDER_RENAME";

    // Log category constants
    public static final String CATEGORY_LOGIN = "LOGIN";
    public static final String CATEGORY_FILE = "FILE";
    public static final String CATEGORY_PERMISSION = "PERMISSION";
    public static final String CATEGORY_ANOMALY = "ANOMALY";

    private static final DateTimeFormatter DFT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // ===================== Core Logging Methods =====================

    public OperationLog log(Integer userId, String operationType, String targetType,
                           Integer targetId, String detail, String result, HttpServletRequest request) {
        OperationLog log = new OperationLog();
        log.setUserId(userId);
        log.setOperationType(operationType);
        log.setTargetType(targetType);
        log.setTargetId(targetId);
        log.setDetail(detail);
        log.setResult(result != null ? result : "SUCCESS");
        if (request != null) {
            log.setIpAddress(getClientIp(request));
            log.setUserAgent(request.getHeader("User-Agent"));
        }
        try {
            return operationLogRepository.save(log);
        } catch (Exception e) {
            System.err.println("[OperationLog] Failed to save log: " + e.getMessage());
            return null;
        }
    }

    public OperationLog logSuccess(Integer userId, String operationType, String targetType,
                                  Integer targetId, String detail, HttpServletRequest request) {
        return log(userId, operationType, targetType, targetId, detail, "SUCCESS", request);
    }

    public OperationLog logFailure(Integer userId, String operationType, String targetType,
                                   Integer targetId, String detail, HttpServletRequest request) {
        return log(userId, operationType, targetType, targetId, detail, "FAILURE", request);
    }

    public OperationLog logSystem(Integer userId, String operationType, String targetType,
                                 Integer targetId, String detail, String result) {
        return log(userId, operationType, targetType, targetId, detail, result, null);
    }

    // ===================== Query Methods =====================

    @Transactional(readOnly = true)
    public Page<OperationLog> findAll(int page, int size) {
        return operationLogRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(page, size));
    }

    @Transactional(readOnly = true)
    public Page<OperationLog> findByCategory(String category, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        return switch (category) {
            case CATEGORY_LOGIN -> operationLogRepository.findByOperationTypeOrderByCreatedAtDesc(TYPE_LOGIN, pageable);
            case CATEGORY_FILE -> operationLogRepository.findByOperationTypeOrderByCreatedAtDesc(TYPE_FILE_UPLOAD, pageable);
            case CATEGORY_PERMISSION -> operationLogRepository.findByOperationTypeOrderByCreatedAtDesc(TYPE_PERMISSION_CHANGE, pageable);
            case CATEGORY_ANOMALY -> operationLogRepository.findAnomalyLogs(pageable);
            default -> operationLogRepository.findAllByOrderByCreatedAtDesc(pageable);
        };
    }

    @Transactional(readOnly = true)
    public Page<OperationLog> findByFilters(
            String category,
            String operationType,
            Integer userId,
            LocalDateTime startDate,
            LocalDateTime endDate,
            String keyword,
            int page,
            int size) {

        Pageable pageable = PageRequest.of(page, size);

        // If category is anomaly, delegate to dedicated method
        if (CATEGORY_ANOMALY.equals(category)) {
            return operationLogRepository.findAnomalyLogs(pageable);
        }

        // Use specification for complex filtering
        return operationLogRepository.findAll(
                (root, query, cb) -> {
                    query.orderBy(cb.desc(root.get("createdAt")));
                    return buildPredicate(root, cb, category, operationType, userId, startDate, endDate, keyword);
                },
                pageable
        );
    }

    @Transactional(readOnly = true)
    public Page<OperationLog> findLoginLogs(int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        List<String> loginTypes = List.of(TYPE_LOGIN, TYPE_LOGOUT, TYPE_LOGIN_FAILED, TYPE_LOGIN_LOCKED);
        return operationLogRepository.findAll(
                (root, query, cb) -> {
                    query.orderBy(cb.desc(root.get("createdAt")));
                    return root.get("operationType").in(loginTypes);
                },
                pageable
        );
    }

    @Transactional(readOnly = true)
    public Page<OperationLog> findFileOperationLogs(int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        List<String> fileTypes = List.of(
                TYPE_FILE_UPLOAD, TYPE_FILE_DOWNLOAD, TYPE_FILE_PREVIEW,
                TYPE_FILE_DELETE, TYPE_FILE_SHARE, TYPE_FILE_SHARE_CANCEL,
                TYPE_FOLDER_CREATE, TYPE_FOLDER_DELETE, TYPE_FILE_RENAME, TYPE_FILE_ROLLBACK,
                TYPE_RECYCLE_RESTORE, TYPE_RECYCLE_PURGE
        );
        return operationLogRepository.findAll(
                (root, query, cb) -> {
                    query.orderBy(cb.desc(root.get("createdAt")));
                    return root.get("operationType").in(fileTypes);
                },
                pageable
        );
    }

    @Transactional(readOnly = true)
    public Page<OperationLog> findPermissionLogs(int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        List<String> permTypes = List.of(TYPE_PERMISSION_CHANGE, TYPE_USER_CREATE, TYPE_USER_UPDATE,
                TYPE_USER_DELETE, TYPE_USER_UNLOCK, TYPE_PASSWORD_CHANGE,
                TYPE_DEPT_CREATE, TYPE_DEPT_UPDATE, TYPE_DEPT_DELETE);
        return operationLogRepository.findAll(
                (root, query, cb) -> {
                    query.orderBy(cb.desc(root.get("createdAt")));
                    return root.get("operationType").in(permTypes);
                },
                pageable
        );
    }

    @Transactional(readOnly = true)
    public Page<OperationLog> findAnomalyLogs(int page, int size) {
        return operationLogRepository.findAnomalyLogs(PageRequest.of(page, size));
    }

    @Transactional(readOnly = true)
    public List<OperationLog> findRecentAnomalyLogs(int limit) {
        Page<OperationLog> page = operationLogRepository.findAnomalyLogs(PageRequest.of(0, limit));
        return page.getContent();
    }

    @Transactional(readOnly = true)
    public long countAnomalyLogs() {
        return operationLogRepository.countByResult("FAILURE");
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getStatistics() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime todayStart = now.toLocalDate().atStartOfDay();
        LocalDateTime weekStart = todayStart.minusDays(7);

        return Map.of(
                "total", operationLogRepository.count(),
                "loginCount", operationLogRepository.countByTypeAndDateRange(TYPE_LOGIN, todayStart, now),
                "loginFailCount", operationLogRepository.countByTypeAndDateRange(TYPE_LOGIN_FAILED, todayStart, now),
                "fileOpsCount", operationLogRepository.countByTypeAndDateRange(TYPE_FILE_UPLOAD, todayStart, now),
                "anomalyCount", countAnomalyLogs()
        );
    }

    private jakarta.persistence.criteria.Predicate buildPredicate(
            jakarta.persistence.criteria.Root<OperationLog> root,
            jakarta.persistence.criteria.CriteriaBuilder cb,
            String category,
            String operationType,
            Integer userId,
            LocalDateTime startDate,
            LocalDateTime endDate,
            String keyword) {

        java.util.List<jakarta.persistence.criteria.Predicate> predicates = new java.util.ArrayList<>();

        if (operationType != null && !operationType.isEmpty()) {
            predicates.add(cb.equal(root.get("operationType"), operationType));
        }

        if (userId != null) {
            predicates.add(cb.equal(root.get("userId"), userId));
        }

        if (startDate != null) {
            predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), startDate));
        }

        if (endDate != null) {
            predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), endDate));
        }

        if (keyword != null && !keyword.isEmpty()) {
            String pattern = "%" + keyword + "%";
            predicates.add(cb.or(
                    cb.like(root.get("detail"), pattern),
                    cb.like(root.get("targetType"), pattern)
            ));
        }

        return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
    }

    public static String getClientIp(HttpServletRequest request) {
        if (request == null) return "UNKNOWN";
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("X-Real-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        }
        if (ip != null && ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }
        if ("0:0:0:0:0:0:0:1".equals(ip) || "::1".equals(ip)) {
            ip = "127.0.0.1";
        }
        return ip;
    }

    public static String formatTime(LocalDateTime dt) {
        return dt == null ? "" : dt.format(DFT);
    }

    public static String getCategoryOfType(String type) {
        if (type == null) return CATEGORY_FILE;
        return switch (type) {
            case TYPE_LOGIN, TYPE_LOGOUT, TYPE_LOGIN_FAILED, TYPE_LOGIN_LOCKED -> CATEGORY_LOGIN;
            case TYPE_PERMISSION_CHANGE, TYPE_USER_CREATE, TYPE_USER_UPDATE, TYPE_USER_DELETE,
                 TYPE_USER_UNLOCK, TYPE_PASSWORD_CHANGE, TYPE_DEPT_CREATE, TYPE_DEPT_UPDATE, TYPE_DEPT_DELETE -> CATEGORY_PERMISSION;
            default -> CATEGORY_FILE;
        };
    }

    // ===================== Chart Data =====================

    @Transactional(readOnly = true)
    public Map<String, Object> getDailyLogTrend(int days) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime start = now.minusDays(days).toLocalDate().atStartOfDay();
        List<OperationLog> logs = operationLogRepository.findAll(
                (root, query, cb) -> {
                    query.orderBy(cb.desc(root.get("createdAt")));
                    return cb.greaterThanOrEqualTo(root.get("createdAt"), start);
                },
                PageRequest.of(0, 10000)
        ).getContent();

        // Group by date
        Map<String, Long> dailyMap = logs.stream()
                .collect(Collectors.groupingBy(
                        log -> log.getCreatedAt().toLocalDate().toString(),
                        Collectors.counting()
                ));

        // Build array of day labels and values
        java.time.format.DateTimeFormatter dateFmt = java.time.format.DateTimeFormatter.ofPattern("MM-dd");
        java.util.List<String> labels = new java.util.ArrayList<>();
        java.util.List<Long> values = new java.util.ArrayList<>();
        for (int i = days - 1; i >= 0; i--) {
            java.time.LocalDate date = now.toLocalDate().minusDays(i);
            String dateStr = date.toString();
            labels.add(date.format(dateFmt));
            values.add(dailyMap.getOrDefault(dateStr, 0L));
        }

        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("labels", labels);
        result.put("values", values);
        return result;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getOperationTypeDistribution() {
        List<OperationLog> logs = operationLogRepository.findAll(
                (root, query, cb) -> {
                    query.orderBy(cb.desc(root.get("createdAt")));
                    return cb.conjunction();
                },
                PageRequest.of(0, 10000)
        ).getContent();

        Map<String, Long> typeMap = logs.stream()
                .collect(Collectors.groupingBy(
                        OperationLog::getOperationType,
                        Collectors.counting()
                ));

        java.util.List<Map<String, Object>> items = new java.util.ArrayList<>();
        typeMap.forEach((type, count) -> {
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("type", type);
            m.put("typeName", getTypeDisplayName(type));
            m.put("category", getCategoryOfType(type));
            m.put("count", count);
            items.add(m);
        });
        items.sort((a, b) -> Long.compare((Long) b.get("count"), (Long) a.get("count")));

        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("items", items);
        result.put("total", logs.size());
        return result;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getAnomalyTypeDistribution() {
        List<OperationLog> anomalyLogs = operationLogRepository.findAnomalyLogs(
                PageRequest.of(0, 10000)
        ).getContent();

        Map<String, Long> anomalyTypeMap = anomalyLogs.stream()
                .collect(Collectors.groupingBy(
                        OperationLog::getOperationType,
                        Collectors.counting()
                ));

        java.util.List<Map<String, Object>> items = new java.util.ArrayList<>();
        anomalyTypeMap.forEach((type, count) -> {
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("type", type);
            m.put("typeName", getTypeDisplayName(type));
            m.put("count", count);
            items.add(m);
        });
        items.sort((a, b) -> Long.compare((Long) b.get("count"), (Long) a.get("count")));

        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("items", items);
        result.put("total", anomalyLogs.size());
        return result;
    }

    private String getTypeDisplayName(String type) {
        if (type == null) return "未知";
        return switch (type) {
            case TYPE_LOGIN -> "登录";
            case TYPE_LOGOUT -> "登出";
            case TYPE_LOGIN_FAILED -> "登录失败";
            case TYPE_LOGIN_LOCKED -> "账号锁定";
            case TYPE_FILE_UPLOAD -> "上传文件";
            case TYPE_FILE_DOWNLOAD -> "下载文件";
            case TYPE_FILE_PREVIEW -> "预览文件";
            case TYPE_FILE_DELETE -> "删除文件";
            case TYPE_FILE_SHARE -> "分享文件";
            case TYPE_FILE_SHARE_CANCEL -> "取消分享";
            case TYPE_PERMISSION_CHANGE -> "权限变更";
            case TYPE_USER_CREATE -> "创建用户";
            case TYPE_USER_UPDATE -> "更新用户";
            case TYPE_USER_DELETE -> "删除用户";
            case TYPE_USER_UNLOCK -> "解锁用户";
            case TYPE_PASSWORD_CHANGE -> "修改密码";
            case TYPE_DEPT_CREATE -> "创建部门";
            case TYPE_DEPT_UPDATE -> "更新部门";
            case TYPE_DEPT_DELETE -> "删除部门";
            case TYPE_RECYCLE_RESTORE -> "恢复文件";
            case TYPE_RECYCLE_PURGE -> "彻底删除";
            case TYPE_FILE_RENAME -> "重命名文件";
            case TYPE_FILE_ROLLBACK -> "版本回滚";
            case TYPE_FILE_EDIT -> "编辑文件";
            case TYPE_FOLDER_CREATE -> "创建文件夹";
            case TYPE_FOLDER_DELETE -> "删除文件夹";
            case TYPE_FOLDER_RENAME -> "重命名文件夹";
            default -> type;
        };
    }
}
