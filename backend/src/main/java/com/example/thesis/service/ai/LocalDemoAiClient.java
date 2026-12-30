package com.example.thesis.service.ai;

import com.example.thesis.dto.AiAdviceDraft;
import com.example.thesis.dto.AiPriorityItem;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 未配置外部大模型时的本地规则演示模式。
 * 它不调用模型、不声称是 AI 生成内容，而是用可复现模板把评审建议整理成可执行的修改清单，
 * 让学生完整体验“输入评审意见 → 得到优先事项 → 改写提纲 → 逐条回复 → 核对清单”的流程。
 */
@Component
public class LocalDemoAiClient {

    private static final Pattern SEGMENT_SPLIT =
            Pattern.compile("(?<=[。；;！？!?\\n])");
    private static final Pattern LIST_PREFIX =
            Pattern.compile("^\\s*(?:\\d+\\s*[.、)）]|[-*•])\\s*");

    public String provider() {
        return "local-demo";
    }

    public String model() {
        return "thesis-coach-demo";
    }

    public AiAdviceDraft generate(AiPromptRequest request) {
        String comments = trimToNull(request.reviewComments());
        String excerpt = trimToNull(request.excerpt());
        String goal = trimToNull(request.goal());
        List<String> segments = splitSegments(comments);
        List<AiPriorityItem> priorities = new ArrayList<>();
        for (String segment : segments) {
            if (priorities.size() >= 6) {
                break;
            }
            priorities.add(toPriority(segment));
        }
        if (priorities.isEmpty()) {
            priorities.addAll(analyzeExcerpt(excerpt));
        }
        if (priorities.isEmpty()) {
            priorities.add(new AiPriorityItem(
                    "中", "尚未提供具体的评审意见或原文片段",
                    "先粘贴评审老师的意见，或提供一段论文摘要/正文，再生成更有针对性的修改计划。",
                    "全文结构"));
        }

        String mode = request.mode() == null ? "" : request.mode().toUpperCase(Locale.ROOT);
        String title = request.projectTitle() == null || request.projectTitle().isBlank()
                ? "当前论文" : request.projectTitle();
        String summary = buildSummary(title, mode, priorities.size(), goal);
        String revision = "EXCERPT_POLISH".equals(mode)
                ? polishScaffold(title, excerpt, priorities)
                : reviewScaffold(priorities);
        List<String> responses = listOrEmpty(request.reviewComments()).isEmpty()
                ? List.of() : buildReviewResponses(priorities);
        List<String> checklist = buildChecklist(mode);
        return new AiAdviceDraft(summary, List.copyOf(priorities), revision, responses, checklist);
    }

    private String buildSummary(String title, String mode, int count, String goal) {
        String prefix = "EXCERPT_POLISH".equals(mode)
                ? "已结合论文片段《" + title + "》的可读性、结构与证据表达，整理出 " + count + " 项润色修改建议。"
                : "已围绕课题《" + title + "》整理评审意见，形成 " + count + " 项按优先级排序的改进任务。";
        String focus = goal == null ? "" : "补充目标已纳入考虑：优先围绕“" + compact(goal, 80) + "”组织修改。";
        return prefix + focus + "建议先处理高优先级问题，再统一检查全文术语、数据和引用的一致性。";
    }

    private AiPriorityItem toPriority(String raw) {
        String segment = compact(raw, 180);
        return new AiPriorityItem(inferLevel(segment), compact(segment, 110),
                suggestionFor(segment), inferLocation(segment));
    }

    private List<String> splitSegments(String comments) {
        List<String> result = new ArrayList<>();
        if (comments == null) {
            return result;
        }
        for (String raw : SEGMENT_SPLIT.split(comments)) {
            String segment = LIST_PREFIX.matcher(raw.trim()).replaceFirst("").trim();
            if (segment.length() >= 4) {
                result.add(segment);
            }
        }
        return result;
    }

    private List<AiPriorityItem> analyzeExcerpt(String excerpt) {
        List<AiPriorityItem> result = new ArrayList<>();
        if (excerpt == null) {
            return result;
        }
        if (excerpt.length() > 260) {
            result.add(new AiPriorityItem("高", "片段较长，中心论点与支撑材料可能分散",
                    "按“中心句—依据/数据—小结”重组段落，每段只回答一个问题；长句拆短。", "原文结构"));
        }
        if (!excerpt.matches("(?s).*\\d.*")) {
            result.add(new AiPriorityItem("中", "片段中没有可核对的数据或具体指标",
                    "保留原有事实与判断；确需定量支撑处补入本人已有数据，缺失处写【需本人补充：…】，不要编造。", "证据表达"));
        }
        if (!excerpt.matches("(?s).*(我们|本文|本课题|本研究).*")) {
            result.add(new AiPriorityItem("中", "研究主体与贡献表述不够明确",
                    "在关键判断处明确写出“本文/本课题”的工作，区分已有研究、课题组基础与本人贡献。", "摘要/引言"));
        }
        if (result.isEmpty()) {
            result.add(new AiPriorityItem("中", "文本结构基本可读，可进一步突出逻辑层次",
                    "在段首补中心句，段中按“观点—依据—分析”展开，段末回扣研究问题并统一术语。", "原文段落"));
        }
        return result;
    }

    private String inferLevel(String text) {
        if (containsAny(text, "错别字", "标点", "排版", "格式规范", "字号")) {
            return "低";
        }
        if (containsAny(text, "必须", "关键", "严重", "不足", "缺少", "没有", "不充分", "不聚焦",
                "问题", "风险", "创新", "贡献", "实验", "数据", "对比", "消融")) {
            return "高";
        }
        return "中";
    }

    private String inferLocation(String text) {
        if (containsAny(text, "摘要", "关键词")) {
            return "摘要";
        }
        if (containsAny(text, "结论", "总结", "展望")) {
            return "结论与展望";
        }
        if (containsAny(text, "实验", "评测", "对比", "基线", "消融", "成功率", "指标", "置信", "结果")) {
            return "实验设计与结果";
        }
        if (containsAny(text, "方法", "模型", "算法", "公式", "训练", "损失", "部署", "架构", "技术路线")) {
            return "方法与技术路线";
        }
        if (containsAny(text, "文献", "引用", "调研", "相关工作", "研究现状")) {
            return "文献综述";
        }
        if (containsAny(text, "引言", "背景", "意义", "问题", "目标", "范围")) {
            return "引言与研究目标";
        }
        if (containsAny(text, "格式", "排版", "图表", "参考文献", "编号")) {
            return "格式与引用";
        }
        return "正文对应章节";
    }

    private String suggestionFor(String text) {
        if (containsAny(text, "创新", "亮点", "贡献", "新颖")) {
            return "把创新点写成“现有做法—本文改动—可量化验证”的对应关系，并在摘要、引言、方法与结论中保持同一表述。";
        }
        if (containsAny(text, "实验", "评测", "数据", "对比", "基线", "消融", "成功率", "置信", "指标", "样本")) {
            return "补充实验设置、基线、指标与消融设计；明确样本量、划分方式和统计口径，区分已完成结果与拟定计划，并用表格或曲线呈现。";
        }
        if (containsAny(text, "结构", "章节", "逻辑", "框架", "组织", "层次")) {
            return "按“背景与问题—研究目标—方法—实验—结论”重排章节；每章开头写清本章回答的问题，段首补中心句。";
        }
        if (containsAny(text, "文献", "引用", "调研", "相关工作", "研究现状")) {
            return "补充近年相关研究并核对引用格式与首次引用顺序；明确已有工作、课题组基础与本文增量，避免把背景材料写成原创贡献。";
        }
        if (containsAny(text, "目标", "范围", "聚焦", "问题")) {
            return "把研究目标收敛为可验证的少数问题，说明研究范围与不做事项；每个目标对应一项实验或交付物。";
        }
        if (containsAny(text, "风险", "进度", "计划", "可行", "备选")) {
            return "把风险写成“触发条件—应对措施—备选方案”，并给每阶段列出交付物、截止时间和验证标准。";
        }
        if (containsAny(text, "写作", "表达", "语言", "格式", "排版", "摘要", "术语", "图表")) {
            return "统一术语与缩写，长句拆分；摘要按问题—方法—结果—贡献重写，图表编号与正文引用逐一核对。";
        }
        return "将意见转成可核对的修改项：标注对应章节，补充依据或示例，并用一句话说明修改后如何回应评审关切。";
    }

    private String reviewScaffold(List<AiPriorityItem> priorities) {
        StringBuilder text = new StringBuilder("【本地演示模式】建议按以下优先级形成修订提纲：\n");
        for (int i = 0; i < Math.min(3, priorities.size()); i++) {
            AiPriorityItem item = priorities.get(i);
            text.append(i + 1).append(". ").append(item.location()).append("：")
                    .append(item.suggestion()).append('\n');
        }
        text.append("以上是修改路径而不是代写正文；请结合本人真实研究与数据完善。");
        return text.toString();
    }

    private String polishScaffold(String title, String excerpt, List<AiPriorityItem> priorities) {
        String head = excerpt == null ? "（未提供原文片段）" : compact(excerpt, 120);
        StringBuilder text = new StringBuilder();
        text.append("【本地演示模式：以下为修改提纲，不是大模型润色稿】\n");
        text.append("围绕课题《").append(title).append("》，建议将原文重组为三层：\n");
        text.append("1. 中心句：用一句话回答本段要证明的论点，并说明与当前课题的关系。\n");
        text.append("2. 证据层：保留原文已有事实与数据，按“已有结果 / 文献依据 / 待补充”排列；缺少数据或引用处写【需本人补充：…】，不要编造。\n");
        text.append("3. 收束句：回到研究目标，说明本段对论文贡献或技术路线的作用，并统一术语与结论强度。\n");
        text.append("优先修改点：").append(priorities.get(0).suggestion()).append('\n');
        text.append("原文开头：“").append(head).append("”");
        return text.toString();
    }

    private List<String> buildReviewResponses(List<AiPriorityItem> priorities) {
        List<String> responses = new ArrayList<>();
        for (AiPriorityItem item : priorities) {
            responses.add("针对“" + compact(item.issue(), 70) + "”：将在“" + item.location() + "”修改，"
                    + item.suggestion() + " 提交修订稿时标注对应页码、图表编号与修改前后差异。");
        }
        return List.copyOf(responses);
    }

    private List<String> buildChecklist(String mode) {
        List<String> checklist = new ArrayList<>();
        checklist.add("逐条对照评审意见，在修订稿中标注修改位置与前后差异。");
        checklist.add("核对所有数据、图表、参考文献均为本人真实研究或可核验资料，不用AI生成内容代替实验与引用。");
        checklist.add("请导师或评审老师复核高优先级修改，并保留版本修改记录。");
        if ("EXCERPT_POLISH".equals(mode)) {
            checklist.add("通读建议文本，确认术语、事实、引用与原文一致，并保留个人写作风格。");
        }
        return List.copyOf(checklist);
    }

    private boolean containsAny(String text, String... words) {
        for (String word : words) {
            if (text.contains(word)) {
                return true;
            }
        }
        return false;
    }

    private List<String> listOrEmpty(String value) {
        return value == null || value.isBlank() ? List.of() : List.of(value);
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
}
