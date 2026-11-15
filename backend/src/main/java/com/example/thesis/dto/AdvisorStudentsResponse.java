package com.example.thesis.dto;

import java.util.List;

public record AdvisorStudentsResponse(
        int studentCount,
        long pendingArtifactCount,
        long pendingWeeklyReportCount,
        long pendingThesisCount,
        long pendingDefenseCount,
        int completedStudentCount,
        int pendingStudentCount,
        int thesisFinalizedCount,
        int defenseCompletedCount,
        int averageCompletionRate,
        List<AdvisorStudentView> students
) {
}
