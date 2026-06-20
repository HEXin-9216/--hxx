package com.example.enterprisedocumentstorageandsharingplatform.dto;

import com.example.enterprisedocumentstorageandsharingplatform.entity.Share;
import lombok.Data;
import java.time.LocalDateTime;

@Data
public class ShareDTO {
    private Integer id;
    private String resourceType;
    private Integer resourceId;
    private String resourceName;
    private Integer createdBy;
    private String creatorName;
    private String shareToken;

    // 分享目标范围
    private String targetType;  // department, user, all
    private Integer targetId;   // 部门ID或用户ID
    private String targetName;  // 用于显示

    private LocalDateTime expireTime;
    private Boolean hasPassword;
    private String remark;
    private Boolean isActive;
    private LocalDateTime createdAt;
    private Boolean isExpired;

    public static ShareDTO fromShare(Share share, String resourceName) {
        ShareDTO dto = new ShareDTO();
        dto.setId(share.getId());
        dto.setResourceType(share.getResourceType().name());
        dto.setResourceId(share.getResourceId());
        dto.setResourceName(resourceName);
        dto.setCreatedBy(share.getCreatedBy());
        dto.setShareToken(share.getShareToken());
        dto.setExpireTime(share.getExpireTime());
        dto.setHasPassword(share.getSharePassword() != null && !share.getSharePassword().isEmpty());
        dto.setRemark(share.getRemark());
        dto.setIsActive(share.getIsActive());
        dto.setCreatedAt(share.getCreatedAt());
        dto.setIsExpired(share.getExpireTime() != null && share.getExpireTime().isBefore(LocalDateTime.now()));

        // 目标范围
        dto.setTargetType(share.getTargetType() != null ? share.getTargetType().name() : "all");
        dto.setTargetId(share.getTargetId());

        return dto;
    }

    public static ShareDTO fromShareWithCreator(Share share, String resourceName, String creatorName) {
        ShareDTO dto = fromShare(share, resourceName);
        dto.setCreatorName(creatorName);
        return dto;
    }
}
