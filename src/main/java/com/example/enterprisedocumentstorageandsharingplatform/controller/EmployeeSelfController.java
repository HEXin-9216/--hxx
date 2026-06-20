package com.example.enterprisedocumentstorageandsharingplatform.controller;

import com.example.enterprisedocumentstorageandsharingplatform.entity.Department;
import com.example.enterprisedocumentstorageandsharingplatform.entity.User;
import com.example.enterprisedocumentstorageandsharingplatform.repository.DepartmentRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.UserRepository;
import com.example.enterprisedocumentstorageandsharingplatform.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 员工个人中心：改资料、改密码
 */
@RestController
@RequestMapping("/api/me")
@RequiredArgsConstructor
public class EmployeeSelfController {

    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final UserService userService;

    @PutMapping("/profile")
    public ResponseEntity<?> updateProfile(@RequestBody UpdateProfileRequest req,
                                          HttpSession session) {
        Integer userId = (Integer) session.getAttribute("userId");
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));
        Optional<User> opt = userRepository.findById(userId);
        if (opt.isEmpty()) return ResponseEntity.status(404).body(Map.of("error", "用户不存在"));
        User u = opt.get();
        if (req.getRealName() != null) u.setRealName(req.getRealName());
        User saved = userRepository.save(u);
        // 同步 session
        session.setAttribute("realName", saved.getRealName());
        return ResponseEntity.ok(toView(saved));
    }

    @PutMapping("/password")
    public ResponseEntity<?> changePassword(@RequestBody ChangePasswordRequest req,
                                            HttpSession session) {
        Integer userId = (Integer) session.getAttribute("userId");
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));

        if (req.getOldPassword() == null || req.getOldPassword().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "请输入旧密码"));
        }
        if (req.getNewPassword() == null || req.getNewPassword().length() < 6) {
            return ResponseEntity.badRequest().body(Map.of("error", "新密码长度不能少于6位"));
        }

        Optional<User> opt = userRepository.findById(userId);
        if (opt.isEmpty()) return ResponseEntity.status(404).body(Map.of("error", "用户不存在"));
        User u = opt.get();

        if (!userService.matches(req.getOldPassword(), u.getPassword())) {
            return ResponseEntity.badRequest().body(Map.of("error", "旧密码不正确"));
        }
        u.setPassword(userService.encodePassword(req.getNewPassword()));
        userRepository.save(u);
        return ResponseEntity.ok(Map.of("message", "密码修改成功"));
    }

    private Map<String, Object> toView(User u) {
        Map<String, Object> m = new HashMap<>();
        m.put("userId", u.getId());
        m.put("username", u.getUsername());
        m.put("realName", u.getRealName());
        m.put("role", u.getRole() != null ? u.getRole().name() : null);
        m.put("departmentId", u.getDepartmentId());
        if (u.getDepartmentId() != null) {
            departmentRepository.findById(u.getDepartmentId())
                    .ifPresent(d -> m.put("departmentName", d.getName()));
        }
        return m;
    }

    @Data
    public static class UpdateProfileRequest {
        private String realName;
    }

    @Data
    public static class ChangePasswordRequest {
        private String oldPassword;
        private String newPassword;
    }
}
