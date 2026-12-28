package com.example.thesis.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdminPasswordResetRequest(
        @NotBlank(message = "新密码不能为空")
        @Size(min = 6, max = 100, message = "密码长度需为 6–100 位")
        String newPassword
) {
}
