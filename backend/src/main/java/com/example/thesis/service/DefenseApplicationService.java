package com.example.thesis.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.thesis.common.ApiException;
import com.example.thesis.dto.DefenseApplicationView;
import com.example.thesis.dto.DefenseApplyRequest;
import com.example.thesis.dto.DefenseResultRequest;
import com.example.thesis.dto.DefenseReviewRequest;
import com.example.thesis.entity.DefenseApplication;
import com.example.thesis.entity.Project;
import com.example.thesis.entity.ThesisDraft;
import com.example.thesis.mapper.DefenseApplicationMapper;
import com.example.thesis.mapper.ProjectMapper;
import com.example.thesis.mapper.ThesisDraftMapper;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * 答辩申请、资格审查、答辩安排与结果录入。
 * 申请前置条件：论文已定稿且导师审阅通过。
 */
@Service
public class DefenseApplicationService {

    public static final String STATUS_SUBMITTED = "SUBMITTED";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_RETURNED = "RETURNED";
    public static final String STATUS_COMPLETED = "COMPLETED";

    public static final String RESULT_PASS = "PASS";
    public static final String RESULT_FAIL = "FAIL";

    private final DefenseApplicationMapper defenseApplicationMapper;
    private final ThesisDraftMapper thesisDraftMapper;
    private final ProjectMapper projectMapper;

    public DefenseApplicationService(
            DefenseApplicationMapper defenseApplicationMapper,
            ThesisDraftMapper thesisDraftMapper,
            ProjectMapper projectMapper
    ) {
        this.defenseApplicationMapper = defenseApplicationMapper;
        this.thesisDraftMapper = thesisDraftMapper;
        this.projectMapper = projectMapper;
    }

    public DefenseApplicationView getForStudent(Long studentId) {
        Project project = requireStudentProject(studentId);
        return toView(findByProject(project.getId()));
    }

    public DefenseApplicationView getForAdvisor(Long advisorId, Long projectId) {
        Project project = requireProject(projectId);
        if (!Objects.equals(project.getAdvisorId(), advisorId)) {
            throw ApiException.forbidden("无权查看该学生的答辩信息");
        }
        return toView(findByProject(projectId));
    }

    /**
     * 供进度聚合内部使用；调用方需自行完成访问控制。
     */
    public DefenseApplicationView getByProject(Long projectId) {
        return toView(findByProject(projectId));
    }

    @Transactional
    public DefenseApplicationView apply(Long studentId, DefenseApplyRequest request) {
        Project project = requireStudentProject(studentId);
        ThesisDraft finalDraft = thesisDraftMapper.selectOne(new LambdaQueryWrapper<ThesisDraft>()
                .eq(ThesisDraft::getProjectId, project.getId())
                .eq(ThesisDraft::getFinalFlag, true)
                .eq(ThesisDraft::getStatus, ThesisDraftService.STATUS_APPROVED)
                .last("LIMIT 1"));
        if (finalDraft == null) {
            throw ApiException.badRequest("论文定稿通过后才能申请答辩");
        }
        String note = trimToNull(request == null ? null : request.applicationNote());
        if (note != null && note.length() > 1000) {
            throw ApiException.badRequest("答辩申请说明不能超过 1000 字");
        }

        DefenseApplication application = findByProject(project.getId());
        if (application == null) {
            application = new DefenseApplication();
            application.setProjectId(project.getId());
            application.setStatus(STATUS_SUBMITTED);
            application.setThesisDraftId(finalDraft.getId());
            application.setApplicationNote(note);
            application.setAppliedAt(LocalDateTime.now());
            try {
                defenseApplicationMapper.insert(application);
            } catch (DataIntegrityViolationException exception) {
                throw ApiException.badRequest("答辩申请正在处理中，请勿重复提交");
            }
            return toView(application);
        }
        if (STATUS_SUBMITTED.equals(application.getStatus())) {
            throw ApiException.badRequest("答辩申请正在等待导师审核，请勿重复提交");
        }
        if (STATUS_APPROVED.equals(application.getStatus())) {
            throw ApiException.badRequest("答辩资格已通过，无需重复申请");
        }
        if (STATUS_COMPLETED.equals(application.getStatus())) {
            throw ApiException.badRequest("答辩已完成，无需重复申请");
        }

        // 被退回后允许修改申请说明并重新提交。
        application.setThesisDraftId(finalDraft.getId());
        application.setApplicationNote(note);
        application.setStatus(STATUS_SUBMITTED);
        application.setAdvisorComment(null);
        application.setDefenseDate(null);
        application.setLocation(null);
        application.setCommittee(null);
        application.setScore(null);
        application.setResult(null);
        application.setResultComment(null);
        application.setAppliedAt(LocalDateTime.now());
        application.setReviewedAt(null);
        application.setCompletedAt(null);
        defenseApplicationMapper.updateById(application);
        return toView(application);
    }

    @Transactional
    public DefenseApplicationView review(Long advisorId, Long applicationId, DefenseReviewRequest request) {
        DefenseApplication application = requireApplication(applicationId);
        requireOwnership(advisorId, application.getProjectId());
        if (!STATUS_SUBMITTED.equals(application.getStatus())) {
            throw ApiException.badRequest("该答辩申请已处理，请勿重复操作");
        }
        String status = request.status() == null ? "" : request.status().trim().toUpperCase(Locale.ROOT);
        if (!STATUS_APPROVED.equals(status) && !STATUS_RETURNED.equals(status)) {
            throw ApiException.badRequest("审核结论只能是 APPROVED 或 RETURNED");
        }
        String comment = trimToNull(request.comment());
        if (STATUS_RETURNED.equals(status) && comment == null) {
            throw ApiException.badRequest("退回时必须填写审核意见");
        }
        if (STATUS_APPROVED.equals(status)) {
            ThesisDraft finalDraft = thesisDraftMapper.selectById(application.getThesisDraftId());
            if (finalDraft == null
                    || !Objects.equals(finalDraft.getProjectId(), application.getProjectId())
                    || !ThesisDraftService.STATUS_APPROVED.equals(finalDraft.getStatus())
                    || !Boolean.TRUE.equals(finalDraft.getFinalFlag())) {
                throw ApiException.badRequest("定稿版本已失效，请学生重新提交答辩申请");
            }
        }
        LocalDateTime reviewedAt = LocalDateTime.now();
        int updated = defenseApplicationMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<DefenseApplication>()
                        .eq(DefenseApplication::getId, application.getId())
                        .eq(DefenseApplication::getStatus, STATUS_SUBMITTED)
                        .set(DefenseApplication::getStatus, status)
                        .set(DefenseApplication::getAdvisorComment, comment)
                        .set(DefenseApplication::getReviewedAt, reviewedAt));
        if (updated == 0) {
            throw ApiException.badRequest("该答辩申请已处理，请勿重复操作");
        }
        application.setStatus(status);
        application.setAdvisorComment(comment);
        application.setReviewedAt(reviewedAt);
        return toView(application);
    }

    @Transactional
    public DefenseApplicationView recordResult(
            Long advisorId,
            Long applicationId,
            DefenseResultRequest request
    ) {
        DefenseApplication application = requireApplication(applicationId);
        requireOwnership(advisorId, application.getProjectId());
        if (STATUS_COMPLETED.equals(application.getStatus())) {
            throw ApiException.badRequest("答辩结果已录入，请勿重复操作");
        }
        if (!STATUS_APPROVED.equals(application.getStatus())) {
            throw ApiException.badRequest("答辩资格审查通过后才能录入答辩结果");
        }
        String result = request.result() == null ? "" : request.result().trim().toUpperCase(Locale.ROOT);
        if (!RESULT_PASS.equals(result) && !RESULT_FAIL.equals(result)) {
            throw ApiException.badRequest("答辩结果只能是 PASS 或 FAIL");
        }
        LocalDateTime completedAt = LocalDateTime.now();
        int updated = defenseApplicationMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<DefenseApplication>()
                        .eq(DefenseApplication::getId, application.getId())
                        .eq(DefenseApplication::getStatus, STATUS_APPROVED)
                        .set(DefenseApplication::getDefenseDate, request.defenseDate())
                        .set(DefenseApplication::getLocation, request.location().trim())
                        .set(DefenseApplication::getCommittee, request.committee().trim())
                        .set(DefenseApplication::getScore, request.score())
                        .set(DefenseApplication::getResult, result)
                        .set(DefenseApplication::getResultComment, trimToNull(request.comment()))
                        .set(DefenseApplication::getStatus, STATUS_COMPLETED)
                        .set(DefenseApplication::getCompletedAt, completedAt));
        if (updated == 0) {
            throw ApiException.badRequest("答辩结果已录入，请勿重复操作");
        }
        application.setDefenseDate(request.defenseDate());
        application.setLocation(request.location().trim());
        application.setCommittee(request.committee().trim());
        application.setScore(request.score());
        application.setResult(result);
        application.setResultComment(trimToNull(request.comment()));
        application.setStatus(STATUS_COMPLETED);
        application.setCompletedAt(completedAt);
        return toView(application);
    }

    private DefenseApplication findByProject(Long projectId) {
        List<DefenseApplication> applications = defenseApplicationMapper.selectList(
                new LambdaQueryWrapper<DefenseApplication>()
                        .eq(DefenseApplication::getProjectId, projectId)
                        .orderByDesc(DefenseApplication::getId)
                        .last("LIMIT 1"));
        return applications.isEmpty() ? null : applications.get(0);
    }

    private DefenseApplication requireApplication(Long applicationId) {
        DefenseApplication application = defenseApplicationMapper.selectById(applicationId);
        if (application == null) {
            throw ApiException.notFound("答辩申请不存在");
        }
        return application;
    }

    private DefenseApplicationView toView(DefenseApplication application) {
        if (application == null) {
            return null;
        }
        Integer versionNo = null;
        if (application.getThesisDraftId() != null) {
            ThesisDraft draft = thesisDraftMapper.selectById(application.getThesisDraftId());
            versionNo = draft == null ? null : draft.getVersionNo();
        }
        return DefenseApplicationView.from(application, versionNo);
    }

    private void requireOwnership(Long advisorId, Long projectId) {
        Project project = requireProject(projectId);
        if (!Objects.equals(project.getAdvisorId(), advisorId)) {
            throw ApiException.forbidden("无权处理该答辩申请");
        }
    }

    private Project requireStudentProject(Long studentId) {
        List<Project> projects = projectMapper.selectList(new LambdaQueryWrapper<Project>()
                .eq(Project::getStudentId, studentId)
                .orderByAsc(Project::getId));
        if (projects.isEmpty()) {
            throw ApiException.notFound("未找到与当前账号关联的课题");
        }
        return projects.get(0);
    }

    private Project requireProject(Long projectId) {
        Project project = projectMapper.selectById(projectId);
        if (project == null) {
            throw ApiException.notFound("学生课题不存在");
        }
        return project;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
