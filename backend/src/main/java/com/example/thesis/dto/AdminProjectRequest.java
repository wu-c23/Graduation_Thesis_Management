package com.example.thesis.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 管理员创建/维护课题。一个学生只能被分配到一个当前课题。
 */
public record AdminProjectRequest(
        @NotBlank(message = "课题名称不能为空")
        @Size(max = 200, message = "课题名称不能超过 200 个字符")
        String title,
        @NotNull(message = "请选择学生")
        Long studentId,
        @NotNull(message = "请选择导师")
        Long advisorId,
        @Size(max = 100, message = "专业不能超过 100 个字符")
        String major,
        @Size(max = 100, message = "研究方向不能超过 100 个字符")
        String researchDirection,
        @Size(max = 50, message = "课题来源不能超过 50 个字符")
        String topicSource,
        @Size(max = 200, message = "关键词不能超过 200 个字符")
        String keywords,
        @Size(max = 1000, message = "课题简介不能超过 1000 个字符")
        String description,
        @Size(max = 20, message = "论文类型不能超过 20 个字符")
        String thesisType
) {
}
