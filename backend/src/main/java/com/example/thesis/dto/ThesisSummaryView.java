package com.example.thesis.dto;

/**
 * 论文阶段摘要：用于学生工作台与导师总览快速判断论文进展。
 */
public record ThesisSummaryView(
        String status,
        String label,
        String description,
        int versionCount,
        Integer latestVersion,
        String latestStatus,
        Integer similarityRate,
        Integer finalVersion,
        Integer finalSimilarityRate
) {
}
