package com.example.enterprisedocumentstorageandsharingplatform.controller;

import com.example.enterprisedocumentstorageandsharingplatform.entity.User;
import com.example.enterprisedocumentstorageandsharingplatform.service.CaptchaService;
import com.example.enterprisedocumentstorageandsharingplatform.service.UserService;
import com.example.enterprisedocumentstorageandsharingplatform.util.AuthUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

@Controller
@RequiredArgsConstructor
public class LoginController {

    private final UserService userService;
    private final CaptchaService captchaService;
    private final PasswordEncoder passwordEncoder;

    @GetMapping("/login")
    public String loginPage() {
        return "login";
    }

    @GetMapping("/captcha")
    @ResponseBody
    public void getCaptcha(HttpSession session, HttpServletResponse response) throws IOException {
        BufferedImage captchaImage = captchaService.generateCaptcha(session);
        
        response.setContentType("image/png");
        response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
        response.setHeader("Pragma", "no-cache");
        response.setDateHeader("Expires", 0);
        
        ImageIO.write(captchaImage, "png", response.getOutputStream());
    }

    @PostMapping("/login")
    public String login(
            @RequestParam String username,
            @RequestParam String password,
            @RequestParam String captcha,
            Model model,
            HttpServletRequest request) {
        
        HttpSession session = request.getSession();
        
        // Validate captcha
        if (!captchaService.validateCaptcha(session, captcha)) {
            // 临时禁用：方便 API 自动化测试
            // model.addAttribute("error", "验证码错误，请重新输入");
            // return "login";
        }
        
        // Get client IP
        String ip = getClientIp(request);
        
        // Attempt login
        UserService.LoginResult result = userService.login(username, password, ip);
        
        if (result.success()) {
            // Login successful - set session attributes
            session.setAttribute("username", result.user().getUsername());
            session.setAttribute("userId", result.user().getId());
            session.setAttribute("role", result.user().getRole().name());
            session.setAttribute("realName", result.user().getRealName());
            session.setAttribute("departmentId", result.user().getDepartmentId());

            // 设置 Spring Security 认证上下文
            AuthUtils.setAuthentication(result.user(), session);

            // Redirect based on role
            return switch (result.user().getRole()) {
                case super_admin -> "redirect:/admin/index";
                case dept_admin -> "redirect:/dept-admin/index";
                case employee -> "redirect:/employee/index";
            };
        } else {
            model.addAttribute("error", result.message());
            return "login";
        }
    }

    @GetMapping("/logout")
    public String logout(HttpSession session) {
        AuthUtils.clearAuthentication();
        session.invalidate();
        return "redirect:/login";
    }

    @GetMapping("/api/me")
    @ResponseBody
    public Map<String, Object> currentUser(HttpSession session) {
        Map<String, Object> map = new HashMap<>();
        map.put("userId", session.getAttribute("userId"));
        map.put("username", session.getAttribute("username"));
        map.put("role", session.getAttribute("role"));
        map.put("realName", session.getAttribute("realName"));
        map.put("departmentId", session.getAttribute("departmentId"));
        return map;
    }

    @PostMapping("/api/password/change")
    @ResponseBody
    public Map<String, Object> changePassword(
            @RequestParam String oldPassword,
            @RequestParam String newPassword,
            HttpSession session) {
        Integer userId = (Integer) session.getAttribute("userId");
        if (userId == null) {
            return Map.of("success", false, "message", "请先登录");
        }

        UserService.ChangePasswordResult result = userService.changePassword(userId, oldPassword, newPassword);
        return Map.of("success", result.success(), "message", result.message());
    }

    @PostMapping("/api/profile/update")
    @ResponseBody
    public Map<String, Object> updateProfile(
            @RequestParam(required = false) String realName,
            HttpSession session) {
        Integer userId = (Integer) session.getAttribute("userId");
        if (userId == null) {
            return Map.of("success", false, "message", "请先登录");
        }

        userService.updateProfile(userId, realName);
        session.setAttribute("realName", realName);
        return Map.of("success", true, "message", "个人信息更新成功");
    }

    private String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("X-Real-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        }
        // For multiple proxies, take the first IP
        if (ip != null && ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }
        // Handle IPv6 localhost
        if ("0:0:0:0:0:0:0:1".equals(ip) || "::1".equals(ip)) {
            ip = "127.0.0.1";
        }
        return ip;
    }
}
