package com.example.thesis.dto;

import com.example.thesis.entity.DefenseApplication;

import java.time.LocalDateTime;

/**
 * 答辩申请与答辩结果视图。
 */
public record DefenseApplicationView(
        Long id,
        Long projectId,
        Long thesisDraftId,
        Integer thesisVersionNo,
        String status,
        String label,
        String applicationNote,
        String advisorComment,
        LocalDateTime defenseDate,
        String location,
        String committee,
        Integer score,
        String result,
        String resultComment,
        LocalDateTime appliedAt,
        LocalDateTime reviewedAt,
        LocalDateTime completedAt
) {

    public static DefenseApplicationView from(DefenseApplication application, Integer thesisVersionNo) {
        return new DefenseApplicationView(
                application.getId(),
                application.getProjectId(),
                application.getThesisDraftId(),
                thesisVersionNo,
                application.getStatus(),
                labelOf(application.getStatus()),
                application.getApplicationNote(),
                application.getAdvisorComment(),
                application.getDefenseDate(),
                application.getLocation(),
                application.getCommittee(),
                application.getScore(),
                application.getResult(),
                application.getResultComment(),
                application.getAppliedAt(),
                application.getReviewedAt(),
                application.getCompletedAt()
        );
    }

    private static String labelOf(String status) {
        if (status == null) {
            return "未申请";
        }
        return switch (status) {
            case "SUBMITTED" -> "待审核";
            case "APPROVED" -> "已通过资格审查";
            case "RETURNED" -> "已退回";
            case "COMPLETED" -> "答辩已完成";
            default -> status;
        };
    }
}
