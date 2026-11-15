package com.example.thesis.controller;

import com.example.thesis.auth.AuthContext;
import com.example.thesis.common.ApiResponse;
import com.example.thesis.dto.AdvisorStudentsResponse;
import com.example.thesis.dto.ArtifactReviewRequest;
import com.example.thesis.dto.ArtifactView;
import com.example.thesis.dto.DefenseApplicationView;
import com.example.thesis.dto.DefenseResultRequest;
import com.example.thesis.dto.DefenseReviewRequest;
import com.example.thesis.dto.DesignReviewRequest;
import com.example.thesis.dto.DesignReviewView;
import com.example.thesis.dto.StudentProjectResponse;
import com.example.thesis.dto.ThesisDraftReviewRequest;
import com.example.thesis.dto.ThesisDraftView;
import com.example.thesis.dto.WeeklyReportReviewRequest;
import com.example.thesis.dto.WeeklyReportView;
import com.example.thesis.service.ArtifactService;
import com.example.thesis.service.DefenseApplicationService;
import com.example.thesis.service.DesignReviewService;
import com.example.thesis.service.ProjectProgressService;
import com.example.thesis.service.ThesisDraftService;
import com.example.thesis.service.WeeklyReportService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/advisor")
public class AdvisorController {

    private final ProjectProgressService projectProgressService;
    private final ArtifactService artifactService;
    private final DesignReviewService designReviewService;
    private final WeeklyReportService weeklyReportService;
    private final ThesisDraftService thesisDraftService;
    private final DefenseApplicationService defenseApplicationService;

    public AdvisorController(
            ProjectProgressService projectProgressService,
            ArtifactService artifactService,
            DesignReviewService designReviewService,
            WeeklyReportService weeklyReportService,
            ThesisDraftService thesisDraftService,
            DefenseApplicationService defenseApplicationService
    ) {
        this.projectProgressService = projectProgressService;
        this.artifactService = artifactService;
        this.designReviewService = designReviewService;
        this.weeklyReportService = weeklyReportService;
        this.thesisDraftService = thesisDraftService;
        this.defenseApplicationService = defenseApplicationService;
    }

    @GetMapping("/students")
    public ApiResponse<AdvisorStudentsResponse> students(HttpServletRequest request) {
        return ApiResponse.ok(projectProgressService.getAdvisorStudents(AuthContext.get(request).id()));
    }

    @GetMapping("/students/{projectId}")
    public ApiResponse<StudentProjectResponse> studentDetail(
            @PathVariable Long projectId,
            HttpServletRequest request
    ) {
        return ApiResponse.ok(projectProgressService.getAdvisorStudentDetail(
                AuthContext.get(request).id(), projectId));
    }

    @PostMapping("/artifacts/{artifactId}/review")
    public ApiResponse<ArtifactView> reviewArtifact(
            @PathVariable Long artifactId,
            @Valid @RequestBody ArtifactReviewRequest reviewRequest,
            HttpServletRequest request
    ) {
        return ApiResponse.ok(artifactService.review(
                AuthContext.get(request).id(), artifactId, reviewRequest));
    }

    @PostMapping("/projects/{projectId}/design-review")
    public ApiResponse<DesignReviewView> designReview(
            @PathVariable Long projectId,
            @Valid @RequestBody DesignReviewRequest reviewRequest,
            HttpServletRequest request
    ) {
        return ApiResponse.ok(designReviewService.create(
                AuthContext.get(request).id(), projectId, reviewRequest));
    }

    @GetMapping("/weekly-reports")
    public ApiResponse<List<WeeklyReportView>> weeklyReports(
            @RequestParam Long projectId,
            HttpServletRequest request
    ) {
        return ApiResponse.ok(weeklyReportService.listForAdvisor(
                AuthContext.get(request).id(), projectId));
    }

    @PostMapping("/weekly-reports/{reportId}/review")
    public ApiResponse<WeeklyReportView> reviewWeeklyReport(
            @PathVariable Long reportId,
            @Valid @RequestBody WeeklyReportReviewRequest reviewRequest,
            HttpServletRequest request
    ) {
        return ApiResponse.ok(weeklyReportService.review(
                AuthContext.get(request).id(), reportId, reviewRequest));
    }

    @GetMapping("/projects/{projectId}/thesis-drafts")
    public ApiResponse<List<ThesisDraftView>> thesisDrafts(
            @PathVariable Long projectId,
            HttpServletRequest request
    ) {
        return ApiResponse.ok(thesisDraftService.listForAdvisor(
                AuthContext.get(request).id(), projectId));
    }

    @PostMapping("/thesis-drafts/{draftId}/review")
    public ApiResponse<ThesisDraftView> reviewThesisDraft(
            @PathVariable Long draftId,
            @Valid @RequestBody ThesisDraftReviewRequest reviewRequest,
            HttpServletRequest request
    ) {
        return ApiResponse.ok(thesisDraftService.review(
                AuthContext.get(request).id(), draftId, reviewRequest));
    }

    @GetMapping("/projects/{projectId}/defense-application")
    public ApiResponse<DefenseApplicationView> defenseApplication(
            @PathVariable Long projectId,
            HttpServletRequest request
    ) {
        return ApiResponse.ok(defenseApplicationService.getForAdvisor(
                AuthContext.get(request).id(), projectId));
    }

    @PostMapping("/defense-applications/{applicationId}/review")
    public ApiResponse<DefenseApplicationView> reviewDefenseApplication(
            @PathVariable Long applicationId,
            @Valid @RequestBody DefenseReviewRequest reviewRequest,
            HttpServletRequest request
    ) {
        return ApiResponse.ok(defenseApplicationService.review(
                AuthContext.get(request).id(), applicationId, reviewRequest));
    }

    @PostMapping("/defense-applications/{applicationId}/result")
    public ApiResponse<DefenseApplicationView> recordDefenseResult(
            @PathVariable Long applicationId,
            @Valid @RequestBody DefenseResultRequest resultRequest,
            HttpServletRequest request
    ) {
        return ApiResponse.ok(defenseApplicationService.recordResult(
                AuthContext.get(request).id(), applicationId, resultRequest));
    }
}
