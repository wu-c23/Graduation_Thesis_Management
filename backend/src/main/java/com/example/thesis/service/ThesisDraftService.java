package com.example.thesis.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.thesis.common.ApiException;
import com.example.thesis.dto.ThesisDraftReviewRequest;
import com.example.thesis.dto.ThesisDraftView;
import com.example.thesis.dto.ThesisSummaryView;
import com.example.thesis.dto.UserView;
import com.example.thesis.entity.DefenseApplication;
import com.example.thesis.entity.Project;
import com.example.thesis.entity.ThesisDraft;
import com.example.thesis.mapper.DefenseApplicationMapper;
import com.example.thesis.mapper.ProjectMapper;
import com.example.thesis.mapper.ThesisDraftMapper;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 论文稿件版本管理：提交、导师审阅、定稿与鉴权下载。
 * 论文稿件独立于六步过程材料，形成“过程 + 论文 + 答辩”的完整论文管理链路。
 */
@Service
public class ThesisDraftService {

    public static final String STATUS_SUBMITTED = "SUBMITTED";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_RETURNED = "RETURNED";

    public static final int MAX_SIMILARITY_FOR_FINAL = 30;

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "docx", "zip");
    private static final int MAX_NAME_LENGTH = 200;
    private static final int MAX_TITLE_LENGTH = 200;

    private final ThesisDraftMapper thesisDraftMapper;
    private final DefenseApplicationMapper defenseApplicationMapper;
    private final ProjectMapper projectMapper;
    private final Path uploadRoot;
    private final long maxSizeBytes;

    public ThesisDraftService(
            ThesisDraftMapper thesisDraftMapper,
            DefenseApplicationMapper defenseApplicationMapper,
            ProjectMapper projectMapper,
            @Value("${app.upload.dir:../uploads}") String uploadDir,
            @Value("${app.upload.max-size-bytes:20971520}") long maxSizeBytes
    ) {
        this.thesisDraftMapper = thesisDraftMapper;
        this.defenseApplicationMapper = defenseApplicationMapper;
        this.projectMapper = projectMapper;
        this.uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
        this.maxSizeBytes = maxSizeBytes;
    }

    public List<ThesisDraftView> listForStudent(Long studentId) {
        Project project = requireStudentProject(studentId);
        return listByProject(project.getId());
    }

    public List<ThesisDraftView> listByProject(Long projectId) {
        return drafts(projectId).stream().map(ThesisDraftView::from).toList();
    }

    public List<ThesisDraftView> listForAdvisor(Long advisorId, Long projectId) {
        Project project = requireProject(projectId);
        if (!Objects.equals(project.getAdvisorId(), advisorId)) {
            throw ApiException.forbidden("无权查看该学生的论文稿件");
        }
        return listByProject(projectId);
    }

    public ThesisSummaryView summary(Long projectId) {
        List<ThesisDraft> drafts = drafts(projectId);
        if (drafts.isEmpty()) {
            return new ThesisSummaryView("NOT_STARTED", "未提交", "尚未提交论文稿件",
                    0, null, null, null, null, null);
        }
        ThesisDraft latest = drafts.get(0);
        ThesisDraft finalDraft = drafts.stream()
                .filter(draft -> Boolean.TRUE.equals(draft.getFinalFlag()))
                .findFirst()
                .orElse(null);
        if (finalDraft != null) {
            return new ThesisSummaryView(
                    "FINALIZED",
                    "已定稿",
                    "第 " + finalDraft.getVersionNo() + " 版已定稿，可申请答辩",
                    drafts.size(),
                    latest.getVersionNo(),
                    latest.getStatus(),
                    latest.getSimilarityRate(),
                    finalDraft.getVersionNo(),
                    finalDraft.getSimilarityRate()
            );
        }
        String status;
        String label;
        String description;
        if (STATUS_SUBMITTED.equals(latest.getStatus())) {
            status = "IN_REVIEW";
            label = "待审阅";
            description = "第 " + latest.getVersionNo() + " 版已提交，等待导师审阅";
        } else if (STATUS_RETURNED.equals(latest.getStatus())) {
            status = "RETURNED";
            label = "已退回";
            description = "第 " + latest.getVersionNo() + " 版被退回，请按意见修改";
        } else if (STATUS_APPROVED.equals(latest.getStatus())) {
            status = "APPROVED";
            label = "待定稿";
            description = "第 " + latest.getVersionNo() + " 版已通过，可确认定稿";
        } else {
            status = "NOT_STARTED";
            label = "未提交";
            description = "尚未提交论文稿件";
        }
        return new ThesisSummaryView(
                status,
                label,
                description,
                drafts.size(),
                latest.getVersionNo(),
                latest.getStatus(),
                latest.getSimilarityRate(),
                null,
                null
        );
    }

    /**
     * 学生提交新版本论文；待审阅期间禁止重复提交，已定稿或答辩资格通过后锁定。
     */
    @Transactional
    public ThesisDraftView submit(
            Long studentId,
            String title,
            String note,
            Integer similarityRate,
            MultipartFile file
    ) {
        Project project = requireStudentProject(studentId);
        ensureThesisEditable(project.getId());
        String cleanTitle = trimToNull(title);
        if (cleanTitle == null) {
            throw ApiException.badRequest("论文题目不能为空");
        }
        if (cleanTitle.length() > MAX_TITLE_LENGTH) {
            throw ApiException.badRequest("论文题目不能超过 200 个字符");
        }
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("请上传论文稿件文件");
        }
        if (similarityRate != null && (similarityRate < 0 || similarityRate > 100)) {
            throw ApiException.badRequest("查重率必须在 0–100 之间");
        }
        String cleanNote = trimToNull(note);
        if (cleanNote != null && cleanNote.length() > 1000) {
            throw ApiException.badRequest("版本说明不能超过 1000 字");
        }

        List<ThesisDraft> drafts = drafts(project.getId());
        ThesisDraft latest = drafts.isEmpty() ? null : drafts.get(0);
        if (latest != null && STATUS_SUBMITTED.equals(latest.getStatus())) {
            throw ApiException.badRequest("论文稿件正在等待导师审阅，请勿重复提交");
        }

        String fileName = sanitizeFileName(file.getOriginalFilename());
        String extension = extensionOf(fileName);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw ApiException.badRequest("论文稿件只支持 PDF、DOCX、ZIP 文件");
        }
        if (file.getSize() > maxSizeBytes) {
            throw ApiException.badRequest("文件大小超过限制");
        }
        String storedPath = storeFile(project.getId(), extension, file);

        // 新版本提交后，旧的定稿标记失效，需重新审阅并确认定稿。
        thesisDraftMapper.update(null, new LambdaUpdateWrapper<ThesisDraft>()
                .eq(ThesisDraft::getProjectId, project.getId())
                .set(ThesisDraft::getFinalFlag, false));

        ThesisDraft draft = new ThesisDraft();
        draft.setProjectId(project.getId());
        draft.setVersionNo(latest == null ? 1 : latest.getVersionNo() + 1);
        draft.setTitle(cleanTitle);
        draft.setFilePath(storedPath);
        draft.setFileName(fileName);
        draft.setNote(cleanNote);
        draft.setSimilarityRate(similarityRate);
        draft.setStatus(STATUS_SUBMITTED);
        draft.setFinalFlag(false);
        draft.setSubmittedAt(LocalDateTime.now());

        try {
            thesisDraftMapper.insert(draft);
        } catch (DataIntegrityViolationException exception) {
            deleteQuietly(uploadRoot.resolve(storedPath));
            throw ApiException.badRequest("论文稿件版本冲突，请刷新后重试");
        } catch (RuntimeException exception) {
            deleteQuietly(uploadRoot.resolve(storedPath));
            throw exception;
        }
        return ThesisDraftView.from(draft);
    }

    /**
     * 导师审阅论文稿件；退回必须填写意见。
     */
    @Transactional
    public ThesisDraftView review(Long advisorId, Long draftId, ThesisDraftReviewRequest request) {
        ThesisDraft draft = requireDraft(draftId);
        Project project = requireProject(draft.getProjectId());
        if (!Objects.equals(project.getAdvisorId(), advisorId)) {
            throw ApiException.forbidden("无权审阅该论文稿件");
        }
        if (!STATUS_SUBMITTED.equals(draft.getStatus())) {
            throw ApiException.badRequest("该论文稿件已审阅，请勿重复操作");
        }
        String status = request.status() == null ? "" : request.status().trim().toUpperCase(Locale.ROOT);
        if (!STATUS_APPROVED.equals(status) && !STATUS_RETURNED.equals(status)) {
            throw ApiException.badRequest("审阅结论只能是 APPROVED 或 RETURNED");
        }
        String comment = trimToNull(request.comment());
        if (STATUS_RETURNED.equals(status) && comment == null) {
            throw ApiException.badRequest("退回时必须填写审阅意见");
        }
        if (request.score() != null && (request.score() < 0 || request.score() > 100)) {
            throw ApiException.badRequest("评分必须在 0–100 之间");
        }
        LocalDateTime reviewedAt = LocalDateTime.now();
        int updated = thesisDraftMapper.update(null, new LambdaUpdateWrapper<ThesisDraft>()
                .eq(ThesisDraft::getId, draft.getId())
                .eq(ThesisDraft::getStatus, STATUS_SUBMITTED)
                .set(ThesisDraft::getStatus, status)
                .set(ThesisDraft::getAdvisorComment, comment)
                .set(ThesisDraft::getScore, request.score())
                .set(ThesisDraft::getReviewedAt, reviewedAt));
        if (updated == 0) {
            throw ApiException.badRequest("该论文稿件已审阅，请勿重复操作");
        }
        draft.setStatus(status);
        draft.setAdvisorComment(comment);
        draft.setScore(request.score());
        draft.setReviewedAt(reviewedAt);
        return ThesisDraftView.from(draft);
    }

    /**
     * 学生确认定稿：只有已通过且查重率不高于 30% 的版本可以定稿。
     */
    @Transactional
    public ThesisDraftView finalizeDraft(Long studentId, Long draftId) {
        Project project = requireStudentProject(studentId);
        ThesisDraft draft = requireDraft(draftId);
        if (!Objects.equals(draft.getProjectId(), project.getId())) {
            throw ApiException.forbidden("无权操作该论文稿件");
        }
        ensureThesisEditable(project.getId());
        List<ThesisDraft> drafts = drafts(project.getId());
        if (drafts.isEmpty() || !Objects.equals(drafts.get(0).getId(), draft.getId())) {
            throw ApiException.badRequest("只有最新版本的已通过稿件可以定稿");
        }
        if (!STATUS_APPROVED.equals(draft.getStatus())) {
            throw ApiException.badRequest("只有导师审阅通过的版本可以定稿");
        }
        if (draft.getSimilarityRate() == null) {
            throw ApiException.badRequest("请先填写查重率后再定稿");
        }
        if (draft.getSimilarityRate() > MAX_SIMILARITY_FOR_FINAL) {
            throw ApiException.badRequest("查重率需不高于 30% 才能定稿");
        }
        int finalized = thesisDraftMapper.update(null, new LambdaUpdateWrapper<ThesisDraft>()
                .eq(ThesisDraft::getId, draft.getId())
                .eq(ThesisDraft::getStatus, STATUS_APPROVED)
                .eq(ThesisDraft::getFinalFlag, false)
                .set(ThesisDraft::getFinalFlag, true));
        if (finalized == 0) {
            throw ApiException.badRequest("该稿件状态已变化，请刷新后重试");
        }
        thesisDraftMapper.update(null, new LambdaUpdateWrapper<ThesisDraft>()
                .eq(ThesisDraft::getProjectId, project.getId())
                .ne(ThesisDraft::getId, draft.getId())
                .set(ThesisDraft::getFinalFlag, false));
        draft.setFinalFlag(true);
        return ThesisDraftView.from(draft);
    }

    public DownloadFile download(Long draftId, UserView user) {
        ThesisDraft draft = requireDraft(draftId);
        Project project = requireProject(draft.getProjectId());
        if ("STUDENT".equals(user.role())) {
            if (!Objects.equals(project.getStudentId(), user.id())) {
                throw ApiException.forbidden("无权下载该论文稿件");
            }
        } else if ("ADVISOR".equals(user.role())) {
            if (!Objects.equals(project.getAdvisorId(), user.id())) {
                throw ApiException.forbidden("无权下载该论文稿件");
            }
        } else {
            throw ApiException.forbidden("当前账号无权下载论文稿件");
        }
        Path path = uploadRoot.resolve(draft.getFilePath()).normalize();
        if (!path.startsWith(uploadRoot) || !Files.isRegularFile(path)) {
            throw ApiException.notFound("文件不存在或已被移除");
        }
        String fileName = draft.getFileName() == null || draft.getFileName().isBlank()
                ? path.getFileName().toString()
                : draft.getFileName();
        return new DownloadFile(path, fileName);
    }

    /**
     * 答辩资格审查通过或答辩完成后，论文稿件锁定，避免答辩材料与定稿不一致。
     */
    private void ensureThesisEditable(Long projectId) {
        DefenseApplication application = defenseApplicationMapper.selectOne(
                new LambdaQueryWrapper<DefenseApplication>()
                        .eq(DefenseApplication::getProjectId, projectId)
                        .last("LIMIT 1"));
        if (application != null) {
            if ("SUBMITTED".equals(application.getStatus())) {
                throw ApiException.badRequest("答辩申请审核中，论文稿件已锁定");
            }
            if ("APPROVED".equals(application.getStatus())
                    || "COMPLETED".equals(application.getStatus())) {
                throw ApiException.badRequest("答辩资格审查已通过，论文稿件已锁定");
            }
        }
    }

    private List<ThesisDraft> drafts(Long projectId) {
        return thesisDraftMapper.selectList(new LambdaQueryWrapper<ThesisDraft>()
                .eq(ThesisDraft::getProjectId, projectId)
                .orderByDesc(ThesisDraft::getVersionNo)
                .orderByDesc(ThesisDraft::getId));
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

    private ThesisDraft requireDraft(Long draftId) {
        ThesisDraft draft = thesisDraftMapper.selectById(draftId);
        if (draft == null) {
            throw ApiException.notFound("论文稿件不存在");
        }
        return draft;
    }

    private String sanitizeFileName(String originalName) {
        if (originalName == null || originalName.isBlank()) {
            throw ApiException.badRequest("文件名为空");
        }
        String name;
        try {
            name = Paths.get(originalName).getFileName().toString();
        } catch (InvalidPathException exception) {
            throw ApiException.badRequest("文件名不合法");
        }
        name = name.replaceAll("[\\r\\n\\t]", "").trim();
        if (name.isEmpty() || name.length() > MAX_NAME_LENGTH) {
            throw ApiException.badRequest("文件名不合法");
        }
        return name;
    }

    private String extensionOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            throw ApiException.badRequest("文件必须包含扩展名");
        }
        return fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private String storeFile(Long projectId, String extension, MultipartFile file) {
        String relativePath = "thesis/" + projectId + "/" + UUID.randomUUID() + "." + extension;
        Path target = uploadRoot.resolve(relativePath).normalize();
        if (!target.startsWith(uploadRoot)) {
            throw ApiException.badRequest("非法的文件路径");
        }
        try {
            Files.createDirectories(target.getParent());
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "文件保存失败");
        }
        return relativePath;
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // 清理失败不影响主流程。
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
