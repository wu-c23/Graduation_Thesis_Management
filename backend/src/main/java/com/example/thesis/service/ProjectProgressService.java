package com.example.thesis.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.thesis.common.ApiException;
import com.example.thesis.dto.AdvisorStudentView;
import com.example.thesis.dto.AdvisorStudentsResponse;
import com.example.thesis.dto.DefenseApplicationView;
import com.example.thesis.dto.ProjectInfoView;
import com.example.thesis.dto.RepoBindingView;
import com.example.thesis.dto.StepStatus;
import com.example.thesis.dto.StudentProjectResponse;
import com.example.thesis.dto.ThesisDraftView;
import com.example.thesis.dto.UserView;
import com.example.thesis.dto.WeeklyReportView;
import com.example.thesis.entity.Artifact;
import com.example.thesis.entity.DefenseApplication;
import com.example.thesis.entity.DesignReview;
import com.example.thesis.entity.Project;
import com.example.thesis.entity.RepoBinding;
import com.example.thesis.entity.ThesisDraft;
import com.example.thesis.entity.User;
import com.example.thesis.entity.WeeklyReport;
import com.example.thesis.mapper.ArtifactMapper;
import com.example.thesis.mapper.DefenseApplicationMapper;
import com.example.thesis.mapper.DesignReviewMapper;
import com.example.thesis.mapper.ProjectMapper;
import com.example.thesis.mapper.RepoBindingMapper;
import com.example.thesis.mapper.ThesisDraftMapper;
import com.example.thesis.mapper.UserMapper;
import com.example.thesis.mapper.WeeklyReportMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 计算六步进度：需求、原型、设计评审、周报、代码仓库、测试报告。
 * 完成步数按“连续完成的前缀”统计，任一步回退都会让后续步骤暂不计入完成数。
 */
@Service
public class ProjectProgressService {

    public static final String TYPE_REQUIREMENT = "REQUIREMENT";
    public static final String TYPE_PROTOTYPE = "PROTOTYPE";
    public static final String TYPE_TEST_REPORT = "TEST_REPORT";

    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_IN_REVIEW = "IN_REVIEW";
    public static final String STATUS_IN_PROGRESS = "IN_PROGRESS";
    public static final String STATUS_RETURNED = "RETURNED";
    public static final String STATUS_NOT_STARTED = "NOT_STARTED";

    private final ProjectMapper projectMapper;
    private final UserMapper userMapper;
    private final ArtifactMapper artifactMapper;
    private final DesignReviewMapper designReviewMapper;
    private final WeeklyReportMapper weeklyReportMapper;
    private final RepoBindingMapper repoBindingMapper;
    private final ThesisDraftMapper thesisDraftMapper;
    private final DefenseApplicationMapper defenseApplicationMapper;
    private final ArtifactService artifactService;
    private final DesignReviewService designReviewService;
    private final WeeklyReportService weeklyReportService;
    private final RepoBindingService repoBindingService;
    private final ThesisDraftService thesisDraftService;
    private final DefenseApplicationService defenseApplicationService;

    public ProjectProgressService(
            ProjectMapper projectMapper,
            UserMapper userMapper,
            ArtifactMapper artifactMapper,
            DesignReviewMapper designReviewMapper,
            WeeklyReportMapper weeklyReportMapper,
            RepoBindingMapper repoBindingMapper,
            ThesisDraftMapper thesisDraftMapper,
            DefenseApplicationMapper defenseApplicationMapper,
            ArtifactService artifactService,
            DesignReviewService designReviewService,
            WeeklyReportService weeklyReportService,
            RepoBindingService repoBindingService,
            ThesisDraftService thesisDraftService,
            DefenseApplicationService defenseApplicationService
    ) {
        this.projectMapper = projectMapper;
        this.userMapper = userMapper;
        this.artifactMapper = artifactMapper;
        this.designReviewMapper = designReviewMapper;
        this.weeklyReportMapper = weeklyReportMapper;
        this.repoBindingMapper = repoBindingMapper;
        this.thesisDraftMapper = thesisDraftMapper;
        this.defenseApplicationMapper = defenseApplicationMapper;
        this.artifactService = artifactService;
        this.designReviewService = designReviewService;
        this.weeklyReportService = weeklyReportService;
        this.repoBindingService = repoBindingService;
        this.thesisDraftService = thesisDraftService;
        this.defenseApplicationService = defenseApplicationService;
    }

    public StudentProjectResponse getStudentProject(Long studentId) {
        List<Project> projects = projectMapper.selectList(new LambdaQueryWrapper<Project>()
                .eq(Project::getStudentId, studentId)
                .orderByAsc(Project::getId));
        if (projects.isEmpty()) {
            throw ApiException.notFound("未找到与当前账号关联的课题");
        }
        return toStudentProject(projects.get(0));
    }

    public AdvisorStudentsResponse getAdvisorStudents(Long advisorId) {
        List<Project> projects = projectMapper.selectList(new LambdaQueryWrapper<Project>()
                .eq(Project::getAdvisorId, advisorId)
                .orderByAsc(Project::getId));
        if (projects.isEmpty()) {
            return new AdvisorStudentsResponse(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, List.of());
        }

        Set<Long> studentIds = projects.stream()
                .map(Project::getStudentId)
                .collect(Collectors.toSet());
        Map<Long, User> students = userMapper.selectBatchIds(studentIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        List<Long> projectIds = projects.stream().map(Project::getId).toList();
        List<Artifact> allArtifacts = artifactMapper.selectList(new LambdaQueryWrapper<Artifact>()
                .in(Artifact::getProjectId, projectIds));
        List<WeeklyReport> allWeeklyReports = weeklyReportMapper.selectList(
                new LambdaQueryWrapper<WeeklyReport>()
                        .in(WeeklyReport::getProjectId, projectIds));
        List<DesignReview> allDesignReviews = designReviewMapper.selectList(
                new LambdaQueryWrapper<DesignReview>()
                        .in(DesignReview::getProjectId, projectIds));
        List<RepoBinding> allBindings = repoBindingMapper.selectList(
                new LambdaQueryWrapper<RepoBinding>()
                        .in(RepoBinding::getProjectId, projectIds));
        List<ThesisDraft> allThesisDrafts = thesisDraftMapper.selectList(
                new LambdaQueryWrapper<ThesisDraft>()
                        .in(ThesisDraft::getProjectId, projectIds)
                        .orderByDesc(ThesisDraft::getVersionNo));
        List<DefenseApplication> allDefenseApplications = defenseApplicationMapper.selectList(
                new LambdaQueryWrapper<DefenseApplication>()
                        .in(DefenseApplication::getProjectId, projectIds));

        Map<Long, Long> pendingByProject = allArtifacts.stream()
                .filter(artifact -> ArtifactService.STATUS_SUBMITTED.equals(artifact.getStatus()))
                .collect(Collectors.groupingBy(Artifact::getProjectId, Collectors.counting()));
        Map<Long, Long> pendingWeeklyByProject = allWeeklyReports.stream()
                .filter(report -> WeeklyReportService.STATUS_SUBMITTED.equals(report.getStatus()))
                .collect(Collectors.groupingBy(WeeklyReport::getProjectId, Collectors.counting()));
        Map<Long, Long> pendingThesisByProject = allThesisDrafts.stream()
                .filter(draft -> ThesisDraftService.STATUS_SUBMITTED.equals(draft.getStatus()))
                .collect(Collectors.groupingBy(ThesisDraft::getProjectId, Collectors.counting()));
        Map<Long, Long> pendingDefenseByProject = allDefenseApplications.stream()
                .filter(application -> DefenseApplicationService.STATUS_SUBMITTED.equals(
                        application.getStatus()))
                .collect(Collectors.groupingBy(DefenseApplication::getProjectId, Collectors.counting()));

        Map<Long, List<ThesisDraft>> draftsByProject = allThesisDrafts.stream()
                .sorted(Comparator.comparing(ThesisDraft::getVersionNo).reversed())
                .collect(Collectors.groupingBy(ThesisDraft::getProjectId));
        Map<Long, DefenseApplication> defenseByProject = new HashMap<>();
        for (DefenseApplication application : allDefenseApplications) {
            defenseByProject.merge(
                    application.getProjectId(),
                    application,
                    (left, right) -> left.getId() >= right.getId() ? left : right
            );
        }

        // 最近动态取材料提交、周报提交、设计评审、仓库同步、论文与答辩节点中的最大值。
        Map<Long, LocalDateTime> lastActiveByProject = new HashMap<>();
        allArtifacts.forEach(artifact -> mergeLastActive(
                lastActiveByProject, artifact.getProjectId(), artifact.getSubmittedAt()));
        allWeeklyReports.forEach(report -> mergeLastActive(
                lastActiveByProject, report.getProjectId(), report.getSubmittedAt()));
        allDesignReviews.forEach(review -> mergeLastActive(
                lastActiveByProject, review.getProjectId(), review.getReviewedAt()));
        allBindings.forEach(binding -> mergeLastActive(
                lastActiveByProject, binding.getProjectId(), binding.getLastSyncAt()));
        allThesisDrafts.forEach(draft -> {
            mergeLastActive(lastActiveByProject, draft.getProjectId(), draft.getSubmittedAt());
            mergeLastActive(lastActiveByProject, draft.getProjectId(), draft.getReviewedAt());
        });
        allDefenseApplications.forEach(application -> {
            mergeLastActive(lastActiveByProject, application.getProjectId(), application.getAppliedAt());
            mergeLastActive(lastActiveByProject, application.getProjectId(), application.getReviewedAt());
            mergeLastActive(lastActiveByProject, application.getProjectId(), application.getCompletedAt());
        });

        List<AdvisorStudentView> views = new ArrayList<>();
        int completedStudents = 0;
        int pendingStudents = 0;
        int thesisFinalizedStudents = 0;
        int defenseCompletedStudents = 0;
        int totalCompletedSteps = 0;
        for (Project project : projects) {
            List<StepStatus> steps = buildSteps(project.getId());
            int completed = completedStepCount(steps);
            int current = currentStep(steps);
            boolean allCompleted = completed == steps.size();
            long pending = pendingByProject.getOrDefault(project.getId(), 0L)
                    + pendingWeeklyByProject.getOrDefault(project.getId(), 0L)
                    + pendingThesisByProject.getOrDefault(project.getId(), 0L)
                    + pendingDefenseByProject.getOrDefault(project.getId(), 0L);
            User student = students.get(project.getStudentId());
            String currentStage = allCompleted ? "全部完成" : steps.get(current - 1).title();
            String currentStatus = allCompleted ? STATUS_COMPLETED : steps.get(current - 1).status();

            List<ThesisDraft> projectDrafts = draftsByProject.getOrDefault(project.getId(), List.of());
            ThesisDraft latestDraft = projectDrafts.isEmpty() ? null : projectDrafts.get(0);
            ThesisDraft finalDraft = projectDrafts.stream()
                    .filter(draft -> Boolean.TRUE.equals(draft.getFinalFlag()))
                    .findFirst()
                    .orElse(null);
            boolean thesisFinalized = finalDraft != null;
            String thesisStatus;
            String thesisStatusLabel;
            if (thesisFinalized) {
                thesisStatus = "FINALIZED";
                thesisStatusLabel = "已定稿";
            } else if (latestDraft == null) {
                thesisStatus = "NOT_STARTED";
                thesisStatusLabel = "未提交";
            } else {
                thesisStatus = switch (latestDraft.getStatus() == null ? "" : latestDraft.getStatus()) {
                    case ThesisDraftService.STATUS_SUBMITTED -> "IN_REVIEW";
                    case ThesisDraftService.STATUS_APPROVED -> "APPROVED";
                    case ThesisDraftService.STATUS_RETURNED -> "RETURNED";
                    default -> "NOT_STARTED";
                };
                thesisStatusLabel = switch (thesisStatus) {
                    case "IN_REVIEW" -> "待审阅";
                    case "APPROVED" -> "待定稿";
                    case "RETURNED" -> "已退回";
                    default -> "未提交";
                };
            }

            DefenseApplication application = defenseByProject.get(project.getId());
            String defenseStatus = application == null
                    ? "NOT_APPLIED"
                    : application.getStatus();
            String defenseStatusLabel = application == null
                    ? "未申请"
                    : DefenseApplicationView.from(application, null).label();

            if (allCompleted) {
                completedStudents++;
            }
            if (pending > 0) {
                pendingStudents++;
            }
            if (thesisFinalized) {
                thesisFinalizedStudents++;
            }
            if (application != null
                    && DefenseApplicationService.STATUS_COMPLETED.equals(application.getStatus())) {
                defenseCompletedStudents++;
            }
            totalCompletedSteps += completed;

            views.add(new AdvisorStudentView(
                    project.getId(),
                    project.getStudentId(),
                    student == null ? "未知学生" : student.getRealName(),
                    student == null ? "" : student.getUsername(),
                    project.getTitle(),
                    completed,
                    current,
                    currentStage,
                    currentStatus,
                    pending,
                    lastActiveByProject.get(project.getId()),
                    steps,
                    thesisStatus,
                    thesisStatusLabel,
                    latestDraft == null ? null : latestDraft.getVersionNo(),
                    latestDraft == null ? null : latestDraft.getSimilarityRate(),
                    thesisFinalized,
                    defenseStatus,
                    defenseStatusLabel,
                    application == null ? null : application.getScore()
            ));
        }

        long pendingArtifactCount = allArtifacts.stream()
                .filter(artifact -> ArtifactService.STATUS_SUBMITTED.equals(artifact.getStatus()))
                .count();
        long pendingWeeklyCount = allWeeklyReports.stream()
                .filter(report -> WeeklyReportService.STATUS_SUBMITTED.equals(report.getStatus()))
                .count();
        long pendingThesisCount = allThesisDrafts.stream()
                .filter(draft -> ThesisDraftService.STATUS_SUBMITTED.equals(draft.getStatus()))
                .count();
        long pendingDefenseCount = allDefenseApplications.stream()
                .filter(application -> DefenseApplicationService.STATUS_SUBMITTED.equals(
                        application.getStatus()))
                .count();
        int averageCompletionRate = (int) Math.round(
                totalCompletedSteps * 100.0 / (views.size() * 6.0));

        return new AdvisorStudentsResponse(
                views.size(),
                pendingArtifactCount,
                pendingWeeklyCount,
                pendingThesisCount,
                pendingDefenseCount,
                completedStudents,
                pendingStudents,
                thesisFinalizedStudents,
                defenseCompletedStudents,
                averageCompletionRate,
                views
        );
    }

    public StudentProjectResponse getAdvisorStudentDetail(Long advisorId, Long projectId) {
        Project project = projectMapper.selectById(projectId);
        if (project == null) {
            throw ApiException.notFound("学生课题不存在");
        }
        if (!Objects.equals(project.getAdvisorId(), advisorId)) {
            throw ApiException.forbidden("无权查看该学生");
        }
        return toStudentProject(project);
    }

    private StudentProjectResponse toStudentProject(Project project) {
        User student = userMapper.selectById(project.getStudentId());
        User advisor = userMapper.selectById(project.getAdvisorId());
        if (student == null || advisor == null) {
            throw ApiException.notFound("课题关联的用户不存在");
        }

        List<StepStatus> steps = buildSteps(project.getId());
        int completed = completedStepCount(steps);
        int current = currentStep(steps);
        boolean allCompleted = completed == steps.size();

        return new StudentProjectResponse(
                project.getId(),
                project.getTitle(),
                ProjectInfoView.from(project),
                UserView.from(student),
                UserView.from(advisor),
                completed,
                current,
                allCompleted,
                steps,
                artifactService.listByProject(project.getId()),
                weeklyReportService.listByProject(project.getId()),
                designReviewService.listByProject(project.getId()),
                repoBindingService.getForProject(project.getId()),
                thesisDraftService.listByProject(project.getId()),
                thesisDraftService.summary(project.getId()),
                defenseApplicationService.getByProject(project.getId())
        );
    }

    private List<StepStatus> buildSteps(Long projectId) {
        Artifact requirement = latestArtifact(projectId, TYPE_REQUIREMENT);
        Artifact prototype = latestArtifact(projectId, TYPE_PROTOTYPE);
        Artifact testReport = latestArtifact(projectId, TYPE_TEST_REPORT);
        DesignReview review = latestReview(projectId);

        StepStatus requirementStep = artifactStep(
                TYPE_REQUIREMENT, "需求文档", requirement, "待提交");
        StepStatus prototypeStep = artifactStep(
                TYPE_PROTOTYPE, "原型", prototype, "待提交");

        List<StepStatus> steps = new ArrayList<>();
        steps.add(requirementStep);
        steps.add(prototypeStep);
        steps.add(reviewStep(review, requirementStep, prototypeStep));
        steps.add(weeklyStep(weeklyReportService.listByProject(projectId)));
        steps.add(repoStep(repoBindingService.getForProject(projectId)));
        steps.add(artifactStep(TYPE_TEST_REPORT, "测试报告", testReport,
                "提交测试报告与用例统计"));
        return steps;
    }

    private StepStatus weeklyStep(List<WeeklyReportView> reports) {
        if (reports.isEmpty()) {
            return new StepStatus("WEEKLY_REPORT", "周报", STATUS_NOT_STARTED,
                    "按周提交进展，至少 1 篇经导师批阅");
        }
        long reviewed = reports.stream()
                .filter(report -> WeeklyReportService.STATUS_REVIEWED.equals(report.status()))
                .count();
        if (reviewed > 0) {
            return new StepStatus("WEEKLY_REPORT", "周报", STATUS_COMPLETED,
                    "导师已批阅 " + reviewed + " 篇周报");
        }
        boolean waiting = reports.stream()
                .anyMatch(report -> WeeklyReportService.STATUS_SUBMITTED.equals(report.status()));
        if (waiting) {
            return new StepStatus("WEEKLY_REPORT", "周报", STATUS_IN_REVIEW,
                    "周报已提交，等待导师批阅");
        }
        return new StepStatus("WEEKLY_REPORT", "周报", STATUS_RETURNED,
                "周报已退回，请修改后重新提交");
    }

    private StepStatus repoStep(RepoBindingView binding) {
        if (binding == null) {
            return new StepStatus("REPO_BINDING", "代码仓库", STATUS_NOT_STARTED,
                    "绑定 GitHub / Gitee 公开仓库后可同步提交统计");
        }
        return switch (binding.syncStatus() == null ? "" : binding.syncStatus()) {
            case RepoBindingService.STATUS_SUCCESS -> new StepStatus(
                    "REPO_BINDING", "代码仓库", STATUS_COMPLETED,
                    "已同步 " + binding.commitCount() + " 次提交");
            case RepoBindingService.STATUS_FAILED -> new StepStatus(
                    "REPO_BINDING", "代码仓库", STATUS_RETURNED,
                    "自动同步失败，可重试或手工填写提交数");
            default -> new StepStatus("REPO_BINDING", "代码仓库", STATUS_IN_PROGRESS,
                    "仓库已绑定，等待同步");
        };
    }

    private StepStatus artifactStep(String key, String title, Artifact artifact, String emptyDescription) {
        if (artifact == null) {
            return new StepStatus(key, title, STATUS_NOT_STARTED, emptyDescription);
        }
        return switch (artifact.getStatus() == null ? "" : artifact.getStatus()) {
            case "APPROVED" -> new StepStatus(key, title, STATUS_COMPLETED, "已通过");
            case "RETURNED" -> new StepStatus(key, title, STATUS_RETURNED, "已退回，请修改后重新提交");
            case "SUBMITTED" -> new StepStatus(key, title, STATUS_IN_REVIEW, "已提交，等待导师审核");
            default -> new StepStatus(key, title, STATUS_NOT_STARTED, "状态未知");
        };
    }

    private StepStatus reviewStep(DesignReview review, StepStatus requirement, StepStatus prototype) {
        boolean materialsReady = STATUS_COMPLETED.equals(requirement.status())
                && STATUS_COMPLETED.equals(prototype.status());
        String score = review == null || review.getScore() == null ? "" : "（" + review.getScore() + " 分）";

        // 材料被重新提交后，旧评审不再视为当前步骤的完成依据。
        if (!materialsReady) {
            if (review != null && "RETURN".equals(review.getResult())) {
                return new StepStatus("DESIGN_REVIEW", "设计评审", STATUS_RETURNED,
                        "评审退回，请修改材料后重新提交");
            }
            return new StepStatus("DESIGN_REVIEW", "设计评审", STATUS_NOT_STARTED,
                    "需求与原型通过后可评审");
        }
        if (review == null) {
            return new StepStatus("DESIGN_REVIEW", "设计评审", STATUS_NOT_STARTED, "等待导师评审");
        }
        if ("PASS".equals(review.getResult())) {
            return new StepStatus("DESIGN_REVIEW", "设计评审", STATUS_COMPLETED, "评审通过" + score);
        }
        return new StepStatus("DESIGN_REVIEW", "设计评审", STATUS_RETURNED,
                "评审退回，请修改后重新评审" + score);
    }

    private Artifact latestArtifact(Long projectId, String type) {
        List<Artifact> artifacts = artifactMapper.selectList(new LambdaQueryWrapper<Artifact>()
                .eq(Artifact::getProjectId, projectId)
                .eq(Artifact::getType, type)
                .orderByDesc(Artifact::getSubmittedAt)
                .orderByDesc(Artifact::getId)
                .last("LIMIT 1"));
        return artifacts.isEmpty() ? null : artifacts.get(0);
    }

    private DesignReview latestReview(Long projectId) {
        List<DesignReview> reviews = designReviewMapper.selectList(new LambdaQueryWrapper<DesignReview>()
                .eq(DesignReview::getProjectId, projectId)
                .orderByDesc(DesignReview::getReviewedAt)
                .orderByDesc(DesignReview::getId)
                .last("LIMIT 1"));
        return reviews.isEmpty() ? null : reviews.get(0);
    }

    private int completedStepCount(List<StepStatus> steps) {
        int count = 0;
        for (StepStatus step : steps) {
            if (!STATUS_COMPLETED.equals(step.status())) {
                break;
            }
            count++;
        }
        return count;
    }

    private int currentStep(List<StepStatus> steps) {
        for (int index = 0; index < steps.size(); index++) {
            if (!STATUS_COMPLETED.equals(steps.get(index).status())) {
                return index + 1;
            }
        }
        return steps.size();
    }

    private void mergeLastActive(
            Map<Long, LocalDateTime> target,
            Long projectId,
            LocalDateTime candidate
    ) {
        if (candidate == null) {
            return;
        }
        target.merge(projectId, candidate, (left, right) -> left.isAfter(right) ? left : right);
    }
}
