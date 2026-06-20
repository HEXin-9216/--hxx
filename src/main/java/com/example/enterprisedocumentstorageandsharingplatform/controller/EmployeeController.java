package com.example.enterprisedocumentstorageandsharingplatform.controller;

import com.example.enterprisedocumentstorageandsharingplatform.entity.User;
import com.example.enterprisedocumentstorageandsharingplatform.util.AuthUtils;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class EmployeeController {

    @GetMapping("/employee/index")
    public String index() {
        requireRole(User.Role.employee);
        return "employee/index";
    }

    @GetMapping("/employee/files")
    public String files() {
        requireRole(User.Role.employee);
        return "employee/files";
    }

    @GetMapping("/employee/file-versions")
    public String fileVersions() {
        requireRole(User.Role.employee);
        return "employee/file-versions";
    }

    @GetMapping("/employee/recycle-bin")
    public String recycleBin() {
        requireRole(User.Role.employee);
        return "employee/recycle-bin";
    }

    @GetMapping("/employee/shares")
    public String shares() {
        requireRole(User.Role.employee);
        return "employee/shares";
    }

    @GetMapping("/employee/profile")
    public String profile() {
        requireRole(User.Role.employee);
        return "employee/profile";
    }

    @GetMapping("/employee/personal-files")
    public String personalFiles() {
        requireRole(User.Role.employee);
        return "employee/personal-files";
    }

    @GetMapping("/employee/my-uploads")
    public String myUploads() {
        requireRole(User.Role.employee);
        return "employee/my-uploads";
    }

    private void requireRole(User.Role requiredRole) {
        User.Role currentRole = AuthUtils.getCurrentUserRole();
        if (currentRole != requiredRole) {
            throw new SecurityException("权限不足：需要 " + requiredRole + " 角色");
        }
    }
}
