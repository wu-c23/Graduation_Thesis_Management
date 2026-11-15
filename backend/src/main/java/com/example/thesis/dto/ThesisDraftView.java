package com.example.thesis.dto;

import com.example.thesis.entity.ThesisDraft;

import java.time.LocalDateTime;

/**
 * 论文稿件版本视图。文件只返回原始文件名，不暴露服务器存储路径。
 */
public record ThesisDraftView(
        Long id,
        Integer versionNo,
        String title,
        String fileName,
        String note,
        Integer similarityRate,
        String status,
        String advisorComment,
        Integer score,
        boolean finalized,
        LocalDateTime submittedAt,
        LocalDateTime reviewedAt
) {

    public static ThesisDraftView from(ThesisDraft draft) {
        return new ThesisDraftView(
                draft.getId(),
                draft.getVersionNo(),
                draft.getTitle(),
                draft.getFileName(),
                draft.getNote(),
                draft.getSimilarityRate(),
                draft.getStatus(),
                draft.getAdvisorComment(),
                draft.getScore(),
                Boolean.TRUE.equals(draft.getFinalFlag()),
                draft.getSubmittedAt(),
                draft.getReviewedAt()
        );
    }
}
