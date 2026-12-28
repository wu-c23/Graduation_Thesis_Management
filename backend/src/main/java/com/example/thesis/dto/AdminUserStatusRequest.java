package com.example.thesis.dto;

import jakarta.validation.constraints.NotNull;

public record AdminUserStatusRequest(
        @NotNull(message = "启用状态不能为空")
        Boolean enabled
) {
}
