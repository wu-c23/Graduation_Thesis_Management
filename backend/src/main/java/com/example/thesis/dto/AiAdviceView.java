package com.example.thesis.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 返回给学生的 AI 改进建议。包含原始输入以便从历史记录恢复查看。
 */
public record AiAdviceView(
        Long id,
        String mode,
        String modeLabel,
        String summary,
        List<AiPriorityItem> priorities,
        String suggestedRevision,
        List<String> reviewResponse,
        List<String> checklist,
        String reviewComments,
        String excerpt,
        String goal,
        String provider,
        String model,
        String notice,
        LocalDateTime createdAt
) {
}
