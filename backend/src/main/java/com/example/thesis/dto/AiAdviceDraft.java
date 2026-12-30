package com.example.thesis.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * 大模型/本地演示模式统一返回的结构化建议草稿。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AiAdviceDraft(
        String summary,
        List<AiPriorityItem> priorities,
        String suggestedRevision,
        List<String> reviewResponse,
        List<String> checklist
) {
}
