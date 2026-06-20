package com.example.enterprisedocumentstorageandsharingplatform.controller;

import com.example.enterprisedocumentstorageandsharingplatform.entity.File;
import com.example.enterprisedocumentstorageandsharingplatform.entity.Folder;
import com.example.enterprisedocumentstorageandsharingplatform.entity.RecycleBin;
import com.example.enterprisedocumentstorageandsharingplatform.repository.FileRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.FolderRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.RecycleBinRepository;
import com.example.enterprisedocumentstorageandsharingplatform.service.OperationLogService;
import com.example.enterprisedocumentstorageandsharingplatform.service.RecycleBinService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 员工个人回收站：只看自己删除的，可恢复 / 永久删除
 *
 * - GET    /api/recycle-bin/my
 * - POST   /api/recycle-bin/my/{id}/restore
 * - DELETE /api/recycle-bin/my/{id}
 */
@RestController
@RequestMapping("/api/recycle-bin/my")
@RequiredArgsConstructor
public class EmployeeRecycleBinController {

    private final RecycleBinRepository recycleBinRepository;
    private final RecycleBinService recycleBinService;
    private final FileRepository fileRepository;
    private final FolderRepository folderRepository;
    private final OperationLogService operationLogService;

    @GetMapping
    public ResponseEntity<?> list(HttpSession session) {
        Integer userId = (Integer) session.getAttribute("userId");
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("error", "请先登录"));
        }
        List<RecycleBin> records = recycleBinRepository.findByDeletedBy(userId);
        List<Map<String, Object>> result = records.stream().map(this::toView).collect(Collectors.toList());
        return ResponseEntity.ok(result);
    }

    @PostMapping("/{id}/restore")
    @Transactional
    public ResponseEntity<?> restore(@PathVariable Integer id, HttpServletRequest req) {
        Integer userId = (Integer) req.getSession().getAttribute("userId");
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        Optional<RecycleBin> opt = recycleBinRepository.findById(id);
        if (opt.isEmpty()) return ResponseEntity.status(404).body(Map.of("error", "记录不存在"));
        RecycleBin rec = opt.get();
        if (!userId.equals(rec.getDeletedBy())) {
            return ResponseEntity.status(403).body(Map.of("error", "无权恢复他人的记录"));
        }
        try {
            recycleBinService.restore(id);
            operationLogService.logSuccess(userId, OperationLogService.TYPE_RECYCLE_RESTORE,
                    rec.getResourceType().name(), rec.getResourceId(),
                    "恢复: " + getResourceName(rec), req);
            return ResponseEntity.ok(Map.of("message", "恢复成功"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<?> permanentlyDelete(@PathVariable Integer id, HttpServletRequest req) {
        Integer userId = (Integer) req.getSession().getAttribute("userId");
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        Optional<RecycleBin> opt = recycleBinRepository.findById(id);
        if (opt.isEmpty()) return ResponseEntity.status(404).body(Map.of("error", "记录不存在"));
        RecycleBin rec = opt.get();
        if (!userId.equals(rec.getDeletedBy())) {
            return ResponseEntity.status(403).body(Map.of("error", "无权删除他人的记录"));
        }
        try {
            recycleBinService.permanentlyDelete(id);
            operationLogService.logSuccess(userId, OperationLogService.TYPE_RECYCLE_PURGE,
                    rec.getResourceType().name(), rec.getResourceId(),
                    "彻底删除: " + getResourceName(rec), req);
            return ResponseEntity.ok(Map.of("message", "已彻底删除"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    private Map<String, Object> toView(RecycleBin rec) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", rec.getId());
        m.put("resourceType", rec.getResourceType() != null ? rec.getResourceType().name() : null);
        m.put("resourceId", rec.getResourceId());
        m.put("resourceName", getResourceName(rec));
        m.put("originalPath", rec.getOriginalPath());
        m.put("deletedBy", rec.getDeletedBy());
        m.put("deletedTime", rec.getDeletedTime());
        m.put("restoreScope", rec.getRestoreScope() != null ? rec.getRestoreScope().name() : null);
        return m;
    }

    private String getResourceName(RecycleBin rec) {
        if (rec.getResourceId() == null) return "[已不存在]";
        if (rec.getResourceType() == RecycleBin.ResourceType.file) {
            return fileRepository.findById(rec.getResourceId()).map(File::getName).orElse("[文件已不存在]");
        } else {
            return folderRepository.findById(rec.getResourceId()).map(Folder::getName).orElse("[文件夹已不存在]");
        }
    }
}
