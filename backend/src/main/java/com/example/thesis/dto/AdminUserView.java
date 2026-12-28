package com.example.thesis.dto;

import java.time.LocalDateTime;

/**
 * 管理员视图：不包含密码哈希、令牌版本等敏感字段。
 */
public record AdminUserView(
        Long id,
        String username,
        String realName,
        String role,
        boolean enabled,
        LocalDateTime createdAt,
        Long projectId,
        String projectTitle,
        Long advisorId,
        String advisorName,
        Long studentCount
) {
}
