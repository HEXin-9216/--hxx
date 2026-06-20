package com.example.enterprisedocumentstorageandsharingplatform.controller;

import com.example.enterprisedocumentstorageandsharingplatform.entity.User;
import com.example.enterprisedocumentstorageandsharingplatform.util.AuthUtils;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Map;

@Controller
public class AdminController {

    @GetMapping("/admin/index")
    public String index() {
        requireRole(User.Role.super_admin);
        return "admin/index";
    }

    @GetMapping("/admin/departments")
    public String departments() {
        requireRole(User.Role.super_admin);
        return "admin/departments";
    }

    @GetMapping("/admin/users")
    public String users() {
        requireRole(User.Role.super_admin);
        return "admin/users";
    }

    @GetMapping("/admin/files")
    public String files() {
        requireRole(User.Role.super_admin);
        return "admin/files";
    }

    @GetMapping("/admin/recycle-bin")
    public String recycleBin() {
        requireRole(User.Role.super_admin);
        return "admin/recycle-bin";
    }

    @GetMapping("/admin/shares")
    public String shares() {
        requireRole(User.Role.super_admin);
        return "admin/shares";
    }

    @GetMapping("/admin/logs")
    public String logs() {
        requireRole(User.Role.super_admin);
        return "admin/logs";
    }

    @GetMapping("/admin/profile")
    public String profile() {
        requireRole(User.Role.super_admin);
        return "admin/profile";
    }

    private void requireRole(User.Role requiredRole) {
        User.Role currentRole = AuthUtils.getCurrentUserRole();
        if (currentRole != requiredRole) {
            throw new SecurityException("权限不足：需要 " + requiredRole + " 角色");
        }
    }

    @GetMapping("/api/admin/check")
    @ResponseBody
    public Map<String, Object> checkAdminAccess() {
        User.Role role = AuthUtils.getCurrentUserRole();
        boolean isAdmin = role == User.Role.super_admin;
        return Map.of("isAdmin", isAdmin, "role", role != null ? role.name() : null);
    }
}
