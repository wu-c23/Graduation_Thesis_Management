package com.example.thesis.service.ai;

/**
 * 传给 AI 提供方的结构化输入。项目上下文由后端根据当前登录学生聚合，不信任前端传入的论文归属。
 */
public record AiPromptRequest(
        String mode,
        String modeLabel,
        String projectTitle,
        String contextText,
        String reviewComments,
        String excerpt,
        String goal
) {
}
