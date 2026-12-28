package com.example.thesis.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 管理员创建学生或导师账号。角色仅允许 STUDENT / ADVISOR。
 */
public record AdminUserCreateRequest(
        @NotBlank(message = "用户名不能为空")
        @Pattern(regexp = "^[A-Za-z0-9_.-]{3,50}$", message = "用户名需为 3–50 位字母、数字、点、下划线或短横线")
        String username,
        @NotBlank(message = "密码不能为空")
        @Size(min = 6, max = 100, message = "密码长度需为 6–100 位")
        String password,
        @NotBlank(message = "姓名不能为空")
        @Size(max = 50, message = "姓名不能超过 50 个字符")
        String realName,
        @NotBlank(message = "角色不能为空")
        String role
) {
}
