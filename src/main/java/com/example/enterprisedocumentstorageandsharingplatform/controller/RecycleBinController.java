package com.example.enterprisedocumentstorageandsharingplatform.controller;

import com.example.enterprisedocumentstorageandsharingplatform.entity.*;
import com.example.enterprisedocumentstorageandsharingplatform.repository.*;
import com.example.enterprisedocumentstorageandsharingplatform.service.OperationLogService;
import com.example.enterprisedocumentstorageandsharingplatform.service.RecycleBinService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/recycle-bin")
@RequiredArgsConstructor
public class RecycleBinController {

    private final RecycleBinService recycleBinService;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final FileRepository fileRepository;
    private final FolderRepository folderRepository;
    private final OperationLogService operationLogService;

    @GetMapping
    public ResponseEntity<List<Map<String, Object>>> list(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String keyword
    ) {
        List<RecycleBin> records;

        if (keyword != null && !keyword.trim().isEmpty()) {
            records = recycleBinService.search(keyword.trim());
        } else if (type != null && !type.isEmpty()) {
            try {
                RecycleBin.ResourceType rt = RecycleBin.ResourceType.valueOf(type);
                records = recycleBinService.findByType(rt);
            } catch (IllegalArgumentException e) {
                records = recycleBinService.findAll();
            }
        } else {
            records = recycleBinService.findAll();
        }

        List<Map<String, Object>> result = records.stream().map(this::toMap).toList();
        return ResponseEntity.ok(result);
    }

    @PostMapping("/{id}/restore")
    @Transactional
    public ResponseEntity<?> restore(@PathVariable Integer id,
            HttpServletRequest httpRequest) {
        try {
            RecycleBin record = recycleBinService.findAll().stream()
                    .filter(r -> r.getId().equals(id)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("记录不存在"));
            String resourceName = getResourceName(record);
            Integer userId = getCurrentUserId(httpRequest);
            recycleBinService.restore(id);
            operationLogService.logSuccess(userId, OperationLogService.TYPE_RECYCLE_RESTORE,
                    record.getResourceType().name(), record.getResourceId(),
                    "恢复文件/文件夹: " + resourceName, httpRequest);
            return ResponseEntity.ok(Map.of("message", "恢复成功"));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<?> permanentlyDelete(@PathVariable Integer id,
            HttpServletRequest httpRequest) {
        try {
            RecycleBin record = recycleBinService.findAll().stream()
                    .filter(r -> r.getId().equals(id)).findFirst()
                    .orElse(null);
            String resourceName = record != null ? getResourceName(record) : "未知";
            Integer userId = getCurrentUserId(httpRequest);
            recycleBinService.permanentlyDelete(id);
            operationLogService.logSuccess(userId, OperationLogService.TYPE_RECYCLE_PURGE,
                    record != null ? record.getResourceType().name() : "UNKNOWN",
                    record != null ? record.getResourceId() : null,
                    "彻底删除: " + resourceName, httpRequest);
            return ResponseEntity.ok(Map.of("message", "彻底删除成功"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @DeleteMapping
    @Transactional
    public ResponseEntity<?> emptyAll(HttpServletRequest httpRequest) {
        int count = recycleBinService.emptyAll();
        Integer userId = getCurrentUserId(httpRequest);
        operationLogService.logSuccess(userId, OperationLogService.TYPE_RECYCLE_PURGE,
                "RECYCLE_BIN", null, "清空回收站 (共删除 " + count + " 条记录)", httpRequest);
        return ResponseEntity.ok(Map.of("message", "已清空回收站，共删除 " + count + " 条记录"));
    }

    @PostMapping("/batch/restore")
    @Transactional
    public ResponseEntity<?> batchRestore(@RequestBody List<Integer> ids,
            HttpServletRequest httpRequest) {
        try {
            Integer userId = getCurrentUserId(httpRequest);
            recycleBinService.batchRestore(ids);
            operationLogService.logSuccess(userId, OperationLogService.TYPE_RECYCLE_RESTORE,
                    "RECYCLE_BIN", null, "批量恢复回收站记录 (共 " + ids.size() + " 条)", httpRequest);
            return ResponseEntity.ok(Map.of("message", "批量恢复成功，共恢复 " + ids.size() + " 条记录"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/batch/delete")
    @Transactional
    public ResponseEntity<?> batchPermanentlyDelete(@RequestBody List<Integer> ids,
            HttpServletRequest httpRequest) {
        try {
            Integer userId = getCurrentUserId(httpRequest);
            recycleBinService.batchPermanentlyDelete(ids);
            operationLogService.logSuccess(userId, OperationLogService.TYPE_RECYCLE_PURGE,
                    "RECYCLE_BIN", null, "批量彻底删除回收站记录 (共 " + ids.size() + " 条)", httpRequest);
            return ResponseEntity.ok(Map.of("message", "批量删除成功，共删除 " + ids.size() + " 条记录"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/count")
    public ResponseEntity<Map<String, Long>> count() {
        return ResponseEntity.ok(Map.of("count", recycleBinService.count()));
    }

    private Map<String, Object> toMap(RecycleBin record) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", record.getId());
        map.put("resourceType", record.getResourceType().name());
        map.put("resourceId", record.getResourceId());
        map.put("originalPath", record.getOriginalPath());
        map.put("deletedBy", record.getDeletedBy());
        map.put("deletedTime", record.getDeletedTime());
        map.put("restoreScope", record.getRestoreScope() != null ? record.getRestoreScope().name() : null);

        // 获取删除人信息
        String deleterName = "未知";
        if (record.getDeletedBy() != null) {
            deleterName = userRepository.findById(record.getDeletedBy())
                    .map(User::getRealName)
                    .orElse(deleterName);
        }
        map.put("deleterName", deleterName);

        // 获取部门信息
        String deptName = null;
        Integer deptId = null;
        if (record.getDeletedBy() != null) {
            Optional<User> user = userRepository.findById(record.getDeletedBy());
            if (user.isPresent() && user.get().getDepartmentId() != null) {
                deptId = user.get().getDepartmentId();
                deptName = departmentRepository.findById(deptId)
                        .map(Department::getName)
                        .orElse(null);
            }
        }
        map.put("deptName", deptName);
        map.put("deptId", deptId);

        // 获取资源名称
        String resourceName = getResourceName(record);
        map.put("resourceName", resourceName);

        return map;
    }

    private String getResourceName(RecycleBin record) {
        if (record.getResourceType() == RecycleBin.ResourceType.file) {
            return fileRepository.findById(record.getResourceId())
                    .map(File::getName)
                    .orElse("[文件不存在]");
        } else {
            return folderRepository.findById(record.getResourceId())
                    .map(Folder::getName)
                    .orElse("[文件夹不存在]");
        }
    }

    private Integer getCurrentUserId(HttpServletRequest request) {
        if (request == null) return 0;
        Object userId = request.getSession().getAttribute("userId");
        if (userId instanceof Integer) return (Integer) userId;
        if (userId instanceof Long) return ((Long) userId).intValue();
        return 0;
    }
}
