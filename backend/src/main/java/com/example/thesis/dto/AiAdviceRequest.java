package com.example.thesis.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 学生向 AI 论文助手提交的输入。条件必填由 Service 校验，便于给出明确中文提示。
 */
public record AiAdviceRequest(
        @NotBlank(message = "请选择 AI 使用场景")
        @Size(max = 30, message = "AI 模式不合法")
        String mode,
        @Size(max = 6000, message = "评审建议不能超过 6000 字")
        String reviewComments,
        @Size(max = 6000, message = "论文片段不能超过 6000 字")
        String excerpt,
        @Size(max = 300, message = "补充目标不能超过 300 字")
        String goal
) {
}
