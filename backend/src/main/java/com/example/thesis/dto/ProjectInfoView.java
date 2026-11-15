package com.example.thesis.dto;

import com.example.thesis.entity.Project;

/**
 * 课题基本信息：专业、研究方向、课题来源、关键词等论文管理要素。
 */
public record ProjectInfoView(
        Long projectId,
        String title,
        String major,
        String researchDirection,
        String topicSource,
        String keywords,
        String description,
        String thesisType
) {

    public static ProjectInfoView from(Project project) {
        return new ProjectInfoView(
                project.getId(),
                project.getTitle(),
                project.getMajor(),
                project.getResearchDirection(),
                project.getTopicSource(),
                project.getKeywords(),
                project.getDescription(),
                project.getThesisType()
        );
    }
}
