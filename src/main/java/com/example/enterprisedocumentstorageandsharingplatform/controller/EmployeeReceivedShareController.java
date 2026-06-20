package com.example.enterprisedocumentstorageandsharingplatform.controller;

import com.example.enterprisedocumentstorageandsharingplatform.dto.ShareDTO;
import com.example.enterprisedocumentstorageandsharingplatform.entity.*;
import com.example.enterprisedocumentstorageandsharingplatform.repository.*;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 员工"收到的共享"
 *
 * 基于Share表的targetType/targetId字段来确定可见性：
 * - targetType=all: 所有登录用户可见
 * - targetType=department: 部门内成员可见
 * - targetType=user: 指定用户可见
 *
 * - GET /api/shares/received
 */
@RestController
@RequestMapping("/api/shares/received")
@RequiredArgsConstructor
public class EmployeeReceivedShareController {

    private final ShareRepository shareRepository;
    private final UserRepository userRepository;
    private final FileRepository fileRepository;
    private final FolderRepository folderRepository;

    @GetMapping
    public ResponseEntity<?> received(HttpSession session) {
        Integer userId = (Integer) session.getAttribute("userId");
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("error", "请先登录"));
        }
        Optional<User> opt = userRepository.findById(userId);
        if (opt.isEmpty()) return ResponseEntity.status(404).body(Map.of("error", "用户不存在"));
        User me = opt.get();
        Integer myDeptId = me.getDepartmentId();

        // 获取当前用户可见的分享
        List<Share> allActive = shareRepository.findAllActive();
        List<ShareDTO> result = new ArrayList<>();

        for (Share s : allActive) {
            // 检查用户是否有权访问此分享
            if (!canAccess(me, myDeptId, s)) {
                continue;
            }

            // 获取资源名
            String resourceName = "";
            if (s.getResourceType() == Share.ResourceType.file) {
                resourceName = fileRepository.findById(s.getResourceId()).map(File::getName).orElse("");
            } else {
                resourceName = folderRepository.findById(s.getResourceId()).map(Folder::getName).orElse("");
            }

            // 获取创建者名
            String creatorName = "";
            Optional<User> creatorOpt = userRepository.findById(s.getCreatedBy());
            if (creatorOpt.isPresent()) {
                User creator = creatorOpt.get();
                creatorName = creator.getRealName() != null ? creator.getRealName() : creator.getUsername();
            }

            result.add(ShareDTO.fromShareWithCreator(s, resourceName, creatorName));
        }
        return ResponseEntity.ok(result);
    }

    /**
     * 检查用户是否有权访问此分享
     */
    private boolean canAccess(User user, Integer myDeptId, Share share) {
        Share.TargetType targetType = share.getTargetType();

        // 所有人可访问
        if (targetType == null || targetType == Share.TargetType.all) {
            return true;
        }

        // 分享给指定部门
        if (targetType == Share.TargetType.department) {
            Integer targetDeptId = share.getTargetId();
            return myDeptId != null && myDeptId.equals(targetDeptId);
        }

        // 分享给指定用户
        if (targetType == Share.TargetType.user) {
            Integer targetUserId = share.getTargetId();
            return user.getId().equals(targetUserId);
        }

        return false;
    }
}
