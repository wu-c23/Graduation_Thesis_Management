package com.example.thesis.dto;

import java.util.List;

public record StudentProjectResponse(
        Long projectId,
        String title,
        ProjectInfoView projectInfo,
        UserView student,
        UserView advisor,
        int completedStepCount,
        int currentStep,
        boolean allCompleted,
        List<StepStatus> steps,
        List<ArtifactView> artifacts,
        List<WeeklyReportView> weeklyReports,
        List<DesignReviewView> designReviews,
        RepoBindingView repoBinding,
        List<ThesisDraftView> thesisDrafts,
        ThesisSummaryView thesisSummary,
        DefenseApplicationView defenseApplication
) {
}
