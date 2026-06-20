package com.example.enterprisedocumentstorageandsharingplatform.controller;

import com.example.enterprisedocumentstorageandsharingplatform.dto.UserDTO;
import com.example.enterprisedocumentstorageandsharingplatform.entity.Department;
import com.example.enterprisedocumentstorageandsharingplatform.entity.User;
import com.example.enterprisedocumentstorageandsharingplatform.repository.DepartmentRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.UserRepository;
import com.example.enterprisedocumentstorageandsharingplatform.service.OperationLogService;
import com.example.enterprisedocumentstorageandsharingplatform.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final UserService userService;
    private final OperationLogService operationLogService;

    @GetMapping
    public ResponseEntity<List<UserDTO>> list(
            @RequestParam(required = false) String departmentId,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String keyword) {

        List<User> users;

        if (keyword != null && !keyword.trim().isEmpty()) {
            users = userRepository.findAll().stream()
                    .filter(u -> u.getUsername().toLowerCase().contains(keyword.toLowerCase())
                            || (u.getRealName() != null && u.getRealName().toLowerCase().contains(keyword.toLowerCase())))
                    .filter(u -> u.getRole() != User.Role.super_admin)
                    .collect(Collectors.toList());
        } else if (role != null && !role.isEmpty()) {
            users = userRepository.findByRoleName(role);
        } else if (departmentId != null && !departmentId.isEmpty()) {
            try {
                Integer deptId = Integer.parseInt(departmentId);
                users = userRepository.findByDepartmentIdAndNotSuperAdmin(deptId);
            } catch (NumberFormatException e) {
                users = userRepository.findAllNonSuperAdmin();
            }
        } else {
            users = userRepository.findAllNonSuperAdmin();
        }

        List<UserDTO> dtos = users.stream().map(user -> {
            String deptName = null;
            if (user.getDepartmentId() != null) {
                deptName = departmentRepository.findById(user.getDepartmentId())
                        .map(Department::getName)
                        .orElse(null);
            }
            return UserDTO.fromEntity(user, deptName);
        }).toList();

        return ResponseEntity.ok(dtos);
    }

    @GetMapping("/{id}")
    public ResponseEntity<UserDTO> get(@PathVariable Integer id) {
        return userRepository.findById(id).map(user -> {
            String deptName = null;
            if (user.getDepartmentId() != null) {
                deptName = departmentRepository.findById(user.getDepartmentId())
                        .map(Department::getName)
                        .orElse(null);
            }
            return ResponseEntity.ok(UserDTO.fromEntity(user, deptName));
        }).orElse(ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<?> create(@Valid @RequestBody CreateUserRequest request,
            HttpServletRequest httpRequest) {
        if (userRepository.findByUsername(request.getUsername()).isPresent()) {
            return ResponseEntity.badRequest().body(Map.of("error", "用户名已存在"));
        }

        if (request.getPassword() == null || request.getPassword().length() < 6) {
            return ResponseEntity.badRequest().body(Map.of("error", "密码长度不能少于6位"));
        }

        User user = new User();
        user.setUsername(request.getUsername());
        user.setPassword(userService.encodePassword(request.getPassword()));
        user.setRealName(request.getRealName());
        user.setRole(request.getRole() != null ? User.Role.valueOf(request.getRole()) : User.Role.employee);
        user.setDepartmentId(request.getDepartmentId());
        user.setLoginFailCount(0);
        user.setIsLocked(false);

        User saved = userRepository.save(user);

        Integer operatorId = getCurrentUserId(httpRequest);
        operationLogService.logSuccess(operatorId, OperationLogService.TYPE_USER_CREATE,
                "USER", saved.getId(),
                "创建用户: " + saved.getUsername() + " (角色: " + saved.getRole() + ")", httpRequest);

        return ResponseEntity.status(HttpStatus.CREATED).body(UserDTO.fromEntity(saved, null));
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> update(@PathVariable Integer id,
                                   @Valid @RequestBody UpdateUserRequest request,
                                   HttpServletRequest httpRequest) {
        return userRepository.findById(id).map(user -> {
            if (request.getRealName() != null) {
                user.setRealName(request.getRealName());
            }
            if (request.getRole() != null) {
                user.setRole(User.Role.valueOf(request.getRole()));
            }
            if (request.getDepartmentId() != null) {
                user.setDepartmentId(request.getDepartmentId());
            }
            if (request.getPassword() != null && !request.getPassword().isEmpty()) {
                if (request.getPassword().length() < 6) {
                    return ResponseEntity.badRequest().body(Map.of("error", "密码长度不能少于6位"));
                }
                user.setPassword(userService.encodePassword(request.getPassword()));
            }

            User saved = userRepository.save(user);

            Integer operatorId = getCurrentUserId(httpRequest);
            operationLogService.logSuccess(operatorId, OperationLogService.TYPE_USER_UPDATE,
                    "USER", saved.getId(),
                    "更新用户: " + saved.getUsername() + " (角色: " + saved.getRole() + ")", httpRequest);

            String deptName = null;
            if (saved.getDepartmentId() != null) {
                deptName = departmentRepository.findById(saved.getDepartmentId())
                        .map(Department::getName)
                        .orElse(null);
            }
            return ResponseEntity.ok(UserDTO.fromEntity(saved, deptName));
        }).orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<?> delete(@PathVariable Integer id,
                                   HttpServletRequest httpRequest) {
        return userRepository.findById(id).map(user -> {
            if (user.getRole() == User.Role.super_admin) {
                return ResponseEntity.badRequest().body(Map.of("error", "无法删除超级管理员"));
            }
            String userName = user.getUsername();
            Integer userId = user.getId();
            Integer operatorId = getCurrentUserId(httpRequest);
            userRepository.delete(user);
            operationLogService.logSuccess(operatorId, OperationLogService.TYPE_USER_DELETE,
                    "USER", userId, "删除用户: " + userName, httpRequest);
            return ResponseEntity.ok(Map.of("message", "用户删除成功"));
        }).orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/{id}/unlock")
    @Transactional
    public ResponseEntity<?> unlock(@PathVariable Integer id,
                                   HttpServletRequest httpRequest) {
        return userRepository.findById(id).map(user -> {
            Integer operatorId = getCurrentUserId(httpRequest);
            userRepository.unlockUser(id);
            operationLogService.logSuccess(operatorId, OperationLogService.TYPE_USER_UNLOCK,
                    "USER", id, "解锁用户: " + user.getUsername(), httpRequest);
            return ResponseEntity.ok(Map.of("message", "用户已解锁"));
        }).orElse(ResponseEntity.notFound().build());
    }

    private Integer getCurrentUserId(HttpServletRequest request) {
        if (request == null) return 0;
        Object userId = request.getSession().getAttribute("userId");
        if (userId instanceof Integer) return (Integer) userId;
        if (userId instanceof Long) return ((Long) userId).intValue();
        return 0;
    }

    @Data
    public static class CreateUserRequest {
        @NotBlank(message = "用户名不能为空")
        private String username;

        @NotBlank(message = "密码不能为空")
        @Size(min = 6, message = "密码长度不能少于6位")
        private String password;

        private String realName;

        private String role = "employee";

        private Integer departmentId;
    }

    @Data
    public static class UpdateUserRequest {
        private String realName;

        private String role;

        private Integer departmentId;

        private String password;
    }
}
