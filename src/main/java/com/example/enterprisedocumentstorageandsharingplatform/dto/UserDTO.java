package com.example.enterprisedocumentstorageandsharingplatform.dto;

import com.example.enterprisedocumentstorageandsharingplatform.entity.User;
import lombok.Data;

@Data
public class UserDTO {
    private Integer id;
    private String username;
    private String realName;
    private String role;
    private Integer departmentId;
    private String departmentName;
    private Boolean isLocked;
    private String lastLoginIp;
    private String lastLoginTime;
    private String createdAt;

    public static UserDTO fromEntity(User user, String departmentName) {
        UserDTO dto = new UserDTO();
        dto.setId(user.getId());
        dto.setUsername(user.getUsername());
        dto.setRealName(user.getRealName());
        dto.setRole(user.getRole() != null ? user.getRole().name() : null);
        dto.setDepartmentId(user.getDepartmentId());
        dto.setDepartmentName(departmentName);
        dto.setIsLocked(user.getIsLocked());
        dto.setLastLoginIp(user.getLastLoginIp());
        dto.setLastLoginTime(user.getLastLoginTime() != null ? user.getLastLoginTime().toString() : null);
        dto.setCreatedAt(user.getCreatedAt() != null ? user.getCreatedAt().toString() : null);
        return dto;
    }
}
