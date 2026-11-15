package com.example.thesis.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 导师审核答辩资格：status 为 APPROVED 或 RETURNED。
 */
public record DefenseReviewRequest(
        @NotBlank(message = "审核结论不能为空")
        String status,

        @Size(max = 1000, message = "审核意见不能超过 1000 字")
        String comment
) {
}
