package com.example.enterprisedocumentstorageandsharingplatform.util;

import com.example.enterprisedocumentstorageandsharingplatform.entity.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Collection;
import java.util.List;

/**
 * 认证工具类 - 提供从Session和SecurityContext获取当前用户信息的统一方法
 */
public class AuthUtils {

    /**
     * 获取当前请求的HttpServletRequest
     */
    public static HttpServletRequest getCurrentRequest() {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attrs != null ? attrs.getRequest() : null;
    }

    /**
     * 获取当前用户的ID
     */
    public static Integer getCurrentUserId() {
        HttpServletRequest request = getCurrentRequest();
        if (request == null) return null;

        HttpSession session = request.getSession(false);
        if (session == null) return null;

        Object userId = session.getAttribute("userId");
        if (userId instanceof Integer) return (Integer) userId;
        if (userId instanceof Long) return ((Long) userId).intValue();
        return null;
    }

    /**
     * 获取当前用户的角色
     */
    public static User.Role getCurrentUserRole() {
        HttpServletRequest request = getCurrentRequest();
        if (request == null) return null;

        HttpSession session = request.getSession(false);
        if (session == null) return null;

        Object role = session.getAttribute("role");
        if (role instanceof String roleStr) {
            try {
                return User.Role.valueOf(roleStr);
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
        return null;
    }

    /**
     * 获取当前用户的用户名
     */
    public static String getCurrentUsername() {
        HttpServletRequest request = getCurrentRequest();
        if (request == null) return null;

        HttpSession session = request.getSession(false);
        if (session == null) return null;

        return (String) session.getAttribute("username");
    }

    /**
     * 获取当前用户的真实姓名
     */
    public static String getCurrentRealName() {
        HttpServletRequest request = getCurrentRequest();
        if (request == null) return null;

        HttpSession session = request.getSession(false);
        if (session == null) return null;

        return (String) session.getAttribute("realName");
    }

    /**
     * 获取当前用户的部门ID
     */
    public static Integer getCurrentDepartmentId() {
        HttpServletRequest request = getCurrentRequest();
        if (request == null) return null;

        HttpSession session = request.getSession(false);
        if (session == null) return null;

        Object deptId = session.getAttribute("departmentId");
        if (deptId instanceof Integer) return (Integer) deptId;
        if (deptId instanceof Long) return ((Long) deptId).intValue();
        return null;
    }

    /**
     * 检查当前用户是否是超级管理员
     */
    public static boolean isSuperAdmin() {
        User.Role role = getCurrentUserRole();
        return role == User.Role.super_admin;
    }

    /**
     * 检查当前用户是否是部门管理员
     */
    public static boolean isDeptAdmin() {
        User.Role role = getCurrentUserRole();
        return role == User.Role.dept_admin;
    }

    /**
     * 检查当前用户是否是普通员工
     */
    public static boolean isEmployee() {
        User.Role role = getCurrentUserRole();
        return role == User.Role.employee;
    }

    /**
     * 设置Spring Security的认证信息
     * 登录成功后调用此方法设置认证上下文
     */
    public static void setAuthentication(User user, HttpSession session) {
        // 设置角色
        String roleName = "ROLE_" + user.getRole().name();
        List<GrantedAuthority> authorities = List.of(new SimpleGrantedAuthority(roleName));

        // 创建认证对象
        Authentication authentication = new Authentication() {
            @Override
            public Object getPrincipal() {
                return user.getId();
            }

            @Override
            public Object getCredentials() {
                return null;
            }

            @Override
            public Object getDetails() {
                return null;
            }

            @Override
            public boolean isAuthenticated() {
                return true;
            }

            @Override
            public void setAuthenticated(boolean isAuthenticated) throws IllegalArgumentException {
            }

            @Override
            public String getName() {
                return user.getUsername();
            }

            @Override
            public Collection<? extends GrantedAuthority> getAuthorities() {
                return authorities;
            }
        };

        // 设置到SecurityContext
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);

        // 同时保持Session中的用户信息（兼容性）
        session.setAttribute("SPRING_SECURITY_CONTEXT", context);
    }

    /**
     * 清除认证信息（登出时调用）
     */
    public static void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    /**
     * 检查请求是否来自AJAX
     */
    public static boolean isAjaxRequest() {
        HttpServletRequest request = getCurrentRequest();
        if (request == null) return false;
        return "XMLHttpRequest".equals(request.getHeader("X-Requested-With"));
    }
}
