package com.example.thesis.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.thesis.common.ApiException;
import com.example.thesis.dto.*;
import com.example.thesis.entity.AiGuidanceRecord;
import com.example.thesis.mapper.AiGuidanceRecordMapper;
import com.example.thesis.service.ai.AiPromptRequest;
import com.example.thesis.service.ai.AiProviderException;
import com.example.thesis.service.ai.LocalDemoAiClient;
import com.example.thesis.service.ai.OpenAiCompatibleClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * AI 论文改进助手：校验输入、聚合当前学生的课题与评审上下文、调用大模型（或本地演示模式）、保存历史。
 * 权限边界：始终使用登录学生自己的 projectId/studentId，不接受前端指定学生或课题。
 */
@Service
public class AiGuidanceService {

    public static final String MODE_REVIEW = "REVIEW_ADVICE";
    public static final String MODE_POLISH = "EXCERPT_POLISH";
    public static final int MAX_REVIEW_CHARS = 6000;
    public static final int MAX_EXCERPT_CHARS = 6000;
    public static final int MAX_GOAL_CHARS = 300;

    private static final String LIVE_NOTICE =
            "本建议由已配置的大模型根据当前课题信息和你本次输入的文本生成，仅作修改参考；请核对事实、数据和引用，由本人完成最终修改。";
    private static final String DEMO_NOTICE =
            "本地演示模式：当前未配置 AI_API_KEY，内容由规则化模板整理，未调用外部大模型；用于体验“评审建议 → 修改计划 → 逐条回复”的完整流程。配置后自动切换为真实大模型。";

    private final AiGuidanceRecordMapper recordMapper;
    private final ProjectProgressService projectProgressService;
    private final OpenAiCompatibleClient openAiClient;
    private final LocalDemoAiClient demoClient;
    private final ObjectMapper objectMapper;

    public AiGuidanceService(
            AiGuidanceRecordMapper recordMapper,
            ProjectProgressService projectProgressService,
            OpenAiCompatibleClient openAiClient,
            LocalDemoAiClient demoClient,
            ObjectMapper objectMapper
    ) {
        this.recordMapper = recordMapper;
        this.projectProgressService = projectProgressService;
        this.openAiClient = openAiClient;
        this.demoClient = demoClient;
        this.objectMapper = objectMapper;
    }

    public AiStatusView status() {
        boolean live = openAiClient.isConfigured();
        return new AiStatusView(
                live,
                live ? "LIVE" : "DEMO",
                live ? openAiClient.provider() : demoClient.provider(),
                live ? openAiClient.model() : demoClient.model(),
                live ? LIVE_NOTICE : DEMO_NOTICE,
                "按评审建议改进",
                "论文片段润色",
                MAX_REVIEW_CHARS,
                MAX_EXCERPT_CHARS
        );
    }

    public AiAdviceView advice(Long studentId, AiAdviceRequest request) {
        String mode = normalizeMode(request.mode());
        String comments = trimToNull(request.reviewComments());
        String excerpt = trimToNull(request.excerpt());
        String goal = trimToNull(request.goal());
        validateInputs(mode, comments, excerpt, goal);

        StudentProjectResponse project = projectProgressService.getStudentProject(studentId);
        boolean live = openAiClient.isConfigured();
        String contextText = buildContext(project);
        AiPromptRequest prompt = new AiPromptRequest(
                mode, modeLabel(mode), project.title(), contextText, comments, excerpt, goal);
        AiAdviceDraft draft;
        String provider;
        String model;
        if (live) {
            try {
                draft = normalizeDraft(openAiClient.generate(prompt));
            } catch (AiProviderException exception) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, exception.getMessage());
            }
            provider = openAiClient.provider();
            model = openAiClient.model();
        } else {
            draft = normalizeDraft(demoClient.generate(prompt));
            provider = demoClient.provider();
            model = demoClient.model();
        }

        AiGuidanceRecord record = new AiGuidanceRecord();
        record.setProjectId(project.projectId());
        record.setStudentId(studentId);
        record.setMode(mode);
        record.setReviewComments(comments);
        record.setExcerpt(excerpt);
        record.setGoal(goal);
        record.setProvider(provider);
        record.setModel(model);
        record.setCreatedAt(LocalDateTime.now());
        try {
            record.setAdviceJson(objectMapper.writeValueAsString(draft));
        } catch (Exception exception) {
            throw new IllegalStateException("无法保存 AI 建议", exception);
        }
        recordMapper.insert(record);
        return toView(record, draft);
    }

    public List<AiAdviceView> history(Long studentId, int requestedLimit) {
        int limit = Math.max(1, Math.min(requestedLimit, 20));
        List<AiGuidanceRecord> records = recordMapper.selectList(
                new LambdaQueryWrapper<AiGuidanceRecord>()
                        .eq(AiGuidanceRecord::getStudentId, studentId)
                        .orderByDesc(AiGuidanceRecord::getCreatedAt)
                        .orderByDesc(AiGuidanceRecord::getId)
                        .last("LIMIT " + limit));
        List<AiAdviceView> views = new ArrayList<>();
        for (AiGuidanceRecord record : records) {
            try {
                AiAdviceDraft draft = normalizeDraft(objectMapper.readValue(record.getAdviceJson(), AiAdviceDraft.class));
                views.add(toView(record, draft));
            } catch (Exception ignored) {
                // 历史记录结构损坏时不阻断其它记录；新生成的记录都会先规范化再序列化。
            }
        }
        return views;
    }

    private AiAdviceView toView(AiGuidanceRecord record, AiAdviceDraft draft) {
        boolean demo = demoClient.provider().equals(record.getProvider());
        return new AiAdviceView(
                record.getId(), record.getMode(), modeLabel(record.getMode()),
                draft.summary(), draft.priorities(), draft.suggestedRevision(),
                draft.reviewResponse(), draft.checklist(),
                record.getReviewComments(), record.getExcerpt(), record.getGoal(),
                record.getProvider(), record.getModel(),
                demo ? DEMO_NOTICE : LIVE_NOTICE,
                record.getCreatedAt()
        );
    }

    private String normalizeMode(String raw) {
        String mode = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (!MODE_REVIEW.equals(mode) && !MODE_POLISH.equals(mode)) {
            throw ApiException.badRequest("AI 模式仅支持 REVIEW_ADVICE（按评审建议改进）或 EXCERPT_POLISH（论文片段润色）");
        }
        return mode;
    }

    private String modeLabel(String mode) {
        return MODE_POLISH.equals(mode) ? "论文片段润色" : "按评审建议改进";
    }

    private void validateInputs(String mode, String comments, String excerpt, String goal) {
        if (comments != null && comments.length() > MAX_REVIEW_CHARS) {
            throw ApiException.badRequest("评审建议不能超过 " + MAX_REVIEW_CHARS + " 字");
        }
        if (excerpt != null && excerpt.length() > MAX_EXCERPT_CHARS) {
            throw ApiException.badRequest("论文片段不能超过 " + MAX_EXCERPT_CHARS + " 字");
        }
        if (goal != null && goal.length() > MAX_GOAL_CHARS) {
            throw ApiException.badRequest("补充目标不能超过 " + MAX_GOAL_CHARS + " 字");
        }
        if (MODE_REVIEW.equals(mode) && comments == null) {
            throw ApiException.badRequest("请先粘贴评审/答辩建议，再生成改进方案");
        }
        if (MODE_POLISH.equals(mode) && (excerpt == null || excerpt.length() < 10)) {
            throw ApiException.badRequest("请提供需要润色的论文片段（至少 10 个字）");
        }
    }

    private String buildContext(StudentProjectResponse project) {
        ProjectInfoView info = project.projectInfo();
        StringBuilder context = new StringBuilder();
        line(context, "课题题目：", project.title());
        if (info != null) {
            line(context, "专业：", info.major());
            line(context, "研究方向：", info.researchDirection());
            line(context, "课题来源：", info.topicSource());
            line(context, "关键词：", info.keywords());
            line(context, "课题简介：", info.description());
            line(context, "论文类型：", info.thesisType());
        }
        List<ThesisDraftView> drafts = project.thesisDrafts() == null ? List.of() : project.thesisDrafts();
        if (drafts.isEmpty()) {
            line(context, "论文进度：", "尚未提交论文稿件（可能处于开题或前期阶段）");
        } else {
            for (int i = 0; i < Math.min(3, drafts.size()); i++) {
                ThesisDraftView draft = drafts.get(i);
                context.append("论文稿 v").append(draft.versionNo()).append("：")
                        .append(nullToEmpty(draft.title())).append("；状态 ").append(nullToEmpty(draft.status()));
                appendIf(context, "；题目说明 ", draft.note());
                appendIf(context, "；查重率 ", draft.similarityRate() == null ? null : draft.similarityRate() + "%");
                appendIf(context, "；导师评语 ", draft.advisorComment());
                appendIf(context, "；评分 ", draft.score() == null ? null : draft.score().toString());
                context.append('\n');
            }
        }
        DefenseApplicationView defense = project.defenseApplication();
        if (defense != null) {
            context.append("答辩记录：状态 ").append(nullToEmpty(defense.label()))
                    .append("；申请说明 ").append(nullToEmpty(defense.applicationNote()));
            appendIf(context, "；资格审查意见 ", defense.advisorComment());
            appendIf(context, "；答辩结果 ", defense.result());
            appendIf(context, "；答辩评语 ", defense.resultComment());
            appendIf(context, "；答辩成绩 ", defense.score() == null ? null : defense.score().toString());
            context.append('\n');
        }
        List<DesignReviewView> reviews = project.designReviews() == null ? List.of() : project.designReviews();
        for (int i = 0; i < Math.min(2, reviews.size()); i++) {
            DesignReviewView review = reviews.get(i);
            if (review.comment() != null && !review.comment().isBlank()) {
                context.append("设计评审（第").append(review.roundNo()).append("轮，")
                        .append(nullToEmpty(review.result())).append("）：")
                        .append(compact(review.comment(), 400)).append('\n');
            }
        }
        return context.toString().trim();
    }

    private void line(StringBuilder builder, String label, String value) {
        if (value != null && !value.isBlank()) {
            builder.append(label).append(value.trim()).append('\n');
        }
    }

    private void appendIf(StringBuilder builder, String label, String value) {
        if (value != null && !value.isBlank()) {
            builder.append(label).append(compact(value, 500));
        }
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private String compact(String value, int max) {
        if (value == null) {
            return "";
        }
        String normalized = value.replaceAll("\\s+", " ").trim();
        return normalized.length() <= max ? normalized : normalized.substring(0, max - 1) + "…";
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private AiAdviceDraft normalizeDraft(AiAdviceDraft draft) {
        if (draft == null || draft.summary() == null || draft.summary().isBlank()) {
            throw new AiProviderException("AI 返回内容缺少总览，请重试");
        }
        List<AiPriorityItem> priorities = new ArrayList<>();
        if (draft.priorities() != null) {
            for (AiPriorityItem item : draft.priorities()) {
                if (item == null || (isBlank(item.issue()) && isBlank(item.suggestion()))) {
                    continue;
                }
                priorities.add(new AiPriorityItem(
                        normalizeLevel(item.level()),
                        limit(item.issue(), 500),
                        limit(item.suggestion(), 1500),
                        isBlank(item.location()) ? "正文对应章节" : limit(item.location(), 80)
                ));
                if (priorities.size() >= 6) {
                    break;
                }
            }
        }
        if (priorities.isEmpty()) {
            throw new AiProviderException("AI 返回内容缺少可执行的改进事项，请重试");
        }
        return new AiAdviceDraft(
                limit(draft.summary(), 2000),
                List.copyOf(priorities),
                limit(draft.suggestedRevision(), 12000),
                cleanStrings(draft.reviewResponse(), 8, 2000),
                cleanStrings(draft.checklist(), 10, 500)
        );
    }

    private String normalizeLevel(String level) {
        if (level == null) {
            return "中";
        }
        String value = level.trim().toUpperCase(Locale.ROOT);
        if (value.contains("高") || value.equals("HIGH")) {
            return "高";
        }
        if (value.contains("低") || value.equals("LOW")) {
            return "低";
        }
        return "中";
    }

    private List<String> cleanStrings(List<String> values, int maxItems, int maxLength) {
        if (values == null) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                result.add(limit(value, maxLength));
            }
            if (result.size() >= maxItems) {
                break;
            }
        }
        return List.copyOf(result);
    }

    private String limit(String value, int max) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max - 1) + "…";
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
