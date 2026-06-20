package com.example.enterprisedocumentstorageandsharingplatform.service;

import com.example.enterprisedocumentstorageandsharingplatform.entity.User;
import com.example.enterprisedocumentstorageandsharingplatform.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.Optional;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private OperationLogService operationLogService;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @org.springframework.beans.factory.annotation.Autowired
    public void setOperationLogService(OperationLogService operationLogService) {
        this.operationLogService = operationLogService;
    }

    private static final int MAX_LOGIN_ATTEMPTS = 5;
    private static final int LOCK_DURATION_MINUTES = 30;

    public Optional<User> findByUsername(String username) {
        return userRepository.findByUsername(username);
    }

    @Transactional
    public LoginResult login(String username, String password, String ip) {
        Optional<User> userOpt = userRepository.findByUsername(username);

        if (userOpt.isEmpty()) {
            tryLog(() -> operationLogService.logFailure(null, OperationLogService.TYPE_LOGIN_FAILED,
                    "USER", null, "登录失败: 用户不存在 (用户名: " + username + ")", getCurrentRequest()));
            return LoginResult.failure("用户名或密码错误");
        }

        User user = userOpt.get();

        // Check if account is locked
        if (user.getIsLocked()) {
            if (user.getLockTime() != null) {
                LocalDateTime unlockTime = user.getLockTime().plusMinutes(LOCK_DURATION_MINUTES);
                if (LocalDateTime.now().isBefore(unlockTime)) {
                    long minutesLeft = java.time.Duration.between(LocalDateTime.now(), unlockTime).toMinutes();
                    return LoginResult.locked(String.format("账号已被锁定，请在 %d 分钟后重试", minutesLeft + 1));
                } else {
                    // Lock expired, reset
                    unlockAccount(user);
                }
            }
        }

        // Verify password
        if (!passwordEncoder.matches(password, user.getPassword())) {
            return handleFailedLogin(user);
        }

        // Login success
        resetLoginAttempts(user, ip);
        tryLog(() -> operationLogService.logSuccess(user.getId(), OperationLogService.TYPE_LOGIN,
                "USER", user.getId(), "用户登录成功", getCurrentRequest()));
        return LoginResult.success(user);
    }

    private LoginResult handleFailedLogin(User user) {
        int failCount = user.getLoginFailCount() == null ? 1 : user.getLoginFailCount() + 1;
        user.setLoginFailCount(failCount);

        if (failCount >= MAX_LOGIN_ATTEMPTS) {
            user.setIsLocked(true);
            user.setLockTime(LocalDateTime.now());
            userRepository.save(user);
            tryLog(() -> operationLogService.logFailure(user.getId(), OperationLogService.TYPE_LOGIN_LOCKED,
                    "USER", user.getId(), "登录失败: 账号被锁定 (连续 " + MAX_LOGIN_ATTEMPTS + " 次密码错误)", getCurrentRequest()));
            return LoginResult.locked(String.format("连续 %d 次密码错误，账号已被锁定 %d 分钟", MAX_LOGIN_ATTEMPTS, LOCK_DURATION_MINUTES));
        }

        int remaining = MAX_LOGIN_ATTEMPTS - failCount;
        userRepository.save(user);
        tryLog(() -> operationLogService.logFailure(user.getId(), OperationLogService.TYPE_LOGIN_FAILED,
                "USER", user.getId(), "登录失败: 密码错误 (剩余 " + remaining + " 次尝试)", getCurrentRequest()));
        return LoginResult.failure(String.format("用户名或密码错误，剩余 %d 次尝试机会", remaining));
    }

    private void resetLoginAttempts(User user, String ip) {
        user.setLoginFailCount(0);
        user.setIsLocked(false);
        user.setLockTime(null);
        user.setLastLoginIp(ip);
        user.setLastLoginTime(LocalDateTime.now());
        userRepository.save(user);
    }

    @Transactional
    public void unlockAccount(User user) {
        user.setIsLocked(false);
        user.setLockTime(null);
        user.setLoginFailCount(0);
        userRepository.save(user);
        tryLog(() -> operationLogService.logSuccess(user.getId(), OperationLogService.TYPE_USER_UNLOCK,
                "USER", user.getId(), "账号解锁成功", getCurrentRequest()));
    }

    @Transactional
    public ChangePasswordResult changePassword(Integer userId, String oldPassword, String newPassword) {
        Optional<User> userOpt = userRepository.findById(userId);
        if (userOpt.isEmpty()) {
            return ChangePasswordResult.failure("用户不存在");
        }

        User user = userOpt.get();

        // Verify old password
        if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
            return ChangePasswordResult.failure("原密码错误");
        }

        // Validate new password
        if (newPassword == null || newPassword.length() < 6) {
            return ChangePasswordResult.failure("新密码长度不能少于6位");
        }

        // Update password
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        tryLog(() -> operationLogService.logSuccess(userId, OperationLogService.TYPE_PASSWORD_CHANGE,
                "USER", userId, "修改密码成功", getCurrentRequest()));

        return ChangePasswordResult.ok();
    }

    @Transactional
    public void updateProfile(Integer userId, String realName) {
        Optional<User> userOpt = userRepository.findById(userId);
        if (userOpt.isPresent()) {
            User user = userOpt.get();
            user.setRealName(realName);
            userRepository.save(user);
        }
    }

    public String encodePassword(String rawPassword) {
        return passwordEncoder.encode(rawPassword);
    }

    public boolean matches(String rawPassword, String encodedPassword) {
        if (rawPassword == null || encodedPassword == null) return false;
        return passwordEncoder.matches(rawPassword, encodedPassword);
    }

    public record ChangePasswordResult(boolean success, String message) {
        public static ChangePasswordResult ok() {
            return new ChangePasswordResult(true, "密码修改成功");
        }

        public static ChangePasswordResult failure(String message) {
            return new ChangePasswordResult(false, message);
        }
    }

    public record LoginResult(boolean success, boolean locked, String message, User user) {
        public static LoginResult success(User user) {
            return new LoginResult(true, false, "登录成功", user);
        }

        public static LoginResult failure(String message) {
            return new LoginResult(false, false, message, null);
        }

        public static LoginResult locked(String message) {
            return new LoginResult(false, true, message, null);
        }
    }

    private HttpServletRequest getCurrentRequest() {
        try {
            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            return attrs != null ? attrs.getRequest() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private void tryLog(Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            System.err.println("[OperationLog] Failed to write log: " + e.getMessage());
        }
    }
}
