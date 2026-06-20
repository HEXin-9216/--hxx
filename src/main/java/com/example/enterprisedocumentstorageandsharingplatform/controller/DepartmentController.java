package com.example.enterprisedocumentstorageandsharingplatform.controller;

import com.example.enterprisedocumentstorageandsharingplatform.entity.Department;
import com.example.enterprisedocumentstorageandsharingplatform.entity.User;
import com.example.enterprisedocumentstorageandsharingplatform.repository.UserRepository;
import com.example.enterprisedocumentstorageandsharingplatform.service.DepartmentService;
import com.example.enterprisedocumentstorageandsharingplatform.service.OperationLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/departments")
@RequiredArgsConstructor
public class DepartmentController {

    private final DepartmentService departmentService;
    private final UserRepository userRepository;
    private final OperationLogService operationLogService;

    @GetMapping
    public ResponseEntity<List<Map<String, Object>>> list() {
        List<Department> departments = departmentService.findAll();
        List<Map<String, Object>> result = departments.stream().map(dept -> {
            Map<String, Object> map = new HashMap<>();
            map.put("id", dept.getId());
            map.put("name", dept.getName());
            map.put("rootFolderId", dept.getRootFolderId());
            map.put("adminUserId", dept.getAdminUserId());
            map.put("description", dept.getDescription());
            map.put("createdAt", dept.getCreatedAt());
            map.put("updatedAt", dept.getUpdatedAt());

            if (dept.getAdminUserId() != null) {
                Optional<User> admin = userRepository.findById(dept.getAdminUserId());
                map.put("adminUserName", admin.map(User::getRealName).orElse("未知"));
            } else {
                map.put("adminUserName", null);
            }

            map.put("userCount", departmentService.countUsers(dept.getId()));
            return map;
        }).toList();

        return ResponseEntity.ok(result);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> get(@PathVariable Integer id) {
        try {
            Department dept = departmentService.findById(id);
            Map<String, Object> map = new HashMap<>();
            map.put("id", dept.getId());
            map.put("name", dept.getName());
            map.put("rootFolderId", dept.getRootFolderId());
            map.put("adminUserId", dept.getAdminUserId());
            map.put("description", dept.getDescription());
            map.put("createdAt", dept.getCreatedAt());
            map.put("updatedAt", dept.getUpdatedAt());

            if (dept.getAdminUserId() != null) {
                Optional<User> admin = userRepository.findById(dept.getAdminUserId());
                map.put("adminUserName", admin.map(User::getRealName).orElse("未知"));
            } else {
                map.put("adminUserName", null);
            }
            map.put("userCount", departmentService.countUsers(id));

            return ResponseEntity.ok(map);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
    }

    @PostMapping
    public ResponseEntity<?> create(@Valid @RequestBody CreateDepartmentRequest request,
            HttpServletRequest httpRequest) {
        try {
            Department dept = departmentService.create(
                    request.getName(),
                    request.getAdminUserId(),
                    request.getDescription()
            );
            Integer operatorId = getCurrentUserId(httpRequest);
            operationLogService.logSuccess(operatorId, OperationLogService.TYPE_DEPT_CREATE,
                    "DEPARTMENT", dept.getId(),
                    "创建部门: " + dept.getName(), httpRequest);
            return ResponseEntity.status(HttpStatus.CREATED).body(dept);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> update(@PathVariable Integer id,
                                    @Valid @RequestBody UpdateDepartmentRequest request,
                                    HttpServletRequest httpRequest) {
        try {
            Department dept = departmentService.update(
                    id,
                    request.getName(),
                    request.getAdminUserId(),
                    request.getDescription()
            );
            Integer operatorId = getCurrentUserId(httpRequest);
            operationLogService.logSuccess(operatorId, OperationLogService.TYPE_DEPT_UPDATE,
                    "DEPARTMENT", id,
                    "更新部门: " + dept.getName(), httpRequest);
            return ResponseEntity.ok(dept);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@PathVariable Integer id,
                                    HttpServletRequest httpRequest) {
        try {
            Department dept = departmentService.findById(id);
            String deptName = dept.getName();
            Integer operatorId = getCurrentUserId(httpRequest);
            departmentService.delete(id);
            operationLogService.logSuccess(operatorId, OperationLogService.TYPE_DEPT_DELETE,
                    "DEPARTMENT", id,
                    "删除部门: " + deptName, httpRequest);
            return ResponseEntity.ok(Map.of("message", "部门删除成功"));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    private Integer getCurrentUserId(HttpServletRequest request) {
        if (request == null) return 0;
        Object userId = request.getSession().getAttribute("userId");
        if (userId instanceof Integer) return (Integer) userId;
        if (userId instanceof Long) return ((Long) userId).intValue();
        return 0;
    }

    @Data
    public static class CreateDepartmentRequest {
        @NotBlank(message = "部门名称不能为空")
        private String name;

        private Integer adminUserId;

        private String description;
    }

    @Data
    public static class UpdateDepartmentRequest {
        private String name;

        private Integer adminUserId;

        private String description;
    }
}
