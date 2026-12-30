package com.example.thesis.service.ai;

import com.example.thesis.dto.AiAdviceDraft;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 兼容 OpenAI Chat Completions 协议的真实大模型客户端。
 * 只读取环境变量提供的密钥；不打印请求/响应正文（含论文片段），也不把密钥回传前端或日志。
 */
@Component
public class OpenAiCompatibleClient {

    private static final String SYSTEM_PROMPT = """
            你是“毕业论文过程管理平台”的论文改进助手，帮助学生根据评审/答辩建议修改和完善自己的毕业论文。
            请严格遵守：
            1. 只依据用户提供的课题信息、论文片段、评审意见；不得编造实验数据、实验结果、参考文献、引用出处、奖项或进度。
            2. 证据不足时必须写【需本人补充：具体缺什么】，不虚构数值、文献或结论；不要代替学生伪造研究结果。
            3. 给出可执行、可核验的修改建议，优先逐条回应评审意见，保留学生原有研究问题、方法与真实结果。
            4. 不得提供规避查重、代写整篇论文、虚构答辩记录等不诚信建议；润色要保留事实与引用。
            5. 使用简体中文，专业、具体、克制。
            只输出一个 JSON 对象，不要 Markdown 代码围栏或额外解释。字段必须为：
            {"summary":"一段总览","priorities":[{"level":"高|中|低","issue":"要解决的问题","suggestion":"具体修改建议","location":"对应章节/位置"}],"suggestedRevision":"改写示例或建议补充的写作提纲；缺证据处用【需本人补充：…】标注","reviewResponse":["逐条回复评审意见的草稿，可为空数组"],"checklist":["本人应核对的检查项"]}
            priorities 生成 3–6 项，按优先级排序；reviewResponse 在提供评审意见时与意见逐条对应；
            EXCERPT_POLISH 模式必须在 suggestedRevision 给出保留事实、术语与引用边界的润色改写稿。
            """;

    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final long timeoutSeconds;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public OpenAiCompatibleClient(
            @Value("${app.ai.base-url:https://api.deepseek.com/v1}") String baseUrl,
            @Value("${app.ai.api-key:}") String apiKey,
            @Value("${app.ai.model:deepseek-chat}") String model,
            @Value("${app.ai.timeout-seconds:45}") long timeoutSeconds,
            ObjectMapper objectMapper
    ) {
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model == null || model.isBlank() ? "deepseek-chat" : model.trim();
        this.timeoutSeconds = Math.max(5, Math.min(timeoutSeconds, 120));
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(Math.min(10, this.timeoutSeconds)))
                .build();
    }

    public String provider() {
        return "openai-compatible";
    }

    public String model() {
        return model;
    }

    public boolean isConfigured() {
        return !apiKey.isBlank() && !baseUrl.isBlank() && !model.isBlank();
    }

    public AiAdviceDraft generate(AiPromptRequest request) {
        if (!isConfigured()) {
            throw new AiProviderException("尚未配置大模型 API Key");
        }
        String body;
        try {
            body = objectMapper.writeValueAsString(buildPayload(request));
        } catch (Exception exception) {
            throw new AiProviderException("无法构造 AI 请求", exception);
        }
        HttpRequest httpRequest;
        try {
            httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint()))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Content-Type", "application/json; charset=utf-8")
                    .header("Accept", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
        } catch (IllegalArgumentException exception) {
            throw new AiProviderException("AI_BASE_URL 配置不是有效的 http(s) 地址");
        }
        HttpResponse<String> response;
        try {
            response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (java.net.http.HttpTimeoutException exception) {
            throw new AiProviderException("AI 服务响应超时（" + timeoutSeconds + " 秒），请稍后重试或缩短输入内容");
        } catch (IOException exception) {
            throw new AiProviderException("无法连接 AI 服务，请检查网络或 AI_BASE_URL 配置", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AiProviderException("AI 请求被中断，请稍后重试", exception);
        }
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            String hint = switch (response.statusCode()) {
                case 401, 403 -> "请检查 AI_API_KEY 是否有权访问该模型";
                case 404 -> "请检查 AI_BASE_URL（应为包含 /v1 的服务根地址）及模型名称";
                case 429 -> "请求过于频繁或额度不足，请稍后再试";
                default -> "请检查 AI 提供方状态、模型名称与请求限额";
            };
            throw new AiProviderException("AI 服务返回 HTTP " + response.statusCode() + "：" + hint);
        }
        try {
            JsonNode root = objectMapper.readTree(response.body());
            JsonNode choices = root.path("choices");
            if (!choices.isArray() || choices.isEmpty()) {
                throw new AiProviderException("AI 返回缺少 choices 内容，请检查模型与接口兼容性");
            }
            String content = choices.get(0).path("message").path("content").asText("");
            String json = stripCodeFence(content);
            AiAdviceDraft draft = objectMapper.readValue(json, AiAdviceDraft.class);
            if (draft == null || draft.summary() == null || draft.summary().isBlank()
                    || draft.priorities() == null || draft.priorities().isEmpty()) {
                throw new AiProviderException("AI 返回内容缺少总览或优先事项，请重试");
            }
            return draft;
        } catch (AiProviderException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new AiProviderException("AI 返回内容不是约定的结构化格式，请重试或更换模型");
        }
    }

    Map<String, Object> buildPayload(AiPromptRequest request) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", model);
        payload.put("temperature", 0.25);
        payload.put("messages", List.of(
                Map.of("role", "system", "content", SYSTEM_PROMPT),
                Map.of("role", "user", "content", buildUserPrompt(request))
        ));
        return payload;
    }

    private String buildUserPrompt(AiPromptRequest request) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("【任务模式】").append(request.modeLabel()).append("（").append(request.mode()).append("）\n");
        if (request.goal() != null && !request.goal().isBlank()) {
            prompt.append("【学生补充目标】").append(request.goal()).append('\n');
        }
        prompt.append("【当前课题与论文上下文】\n").append(request.contextText()).append('\n');
        if (request.reviewComments() != null && !request.reviewComments().isBlank()) {
            prompt.append("【评审/答辩建议（用户本次输入，可能包含多条）】\n")
                    .append(request.reviewComments()).append('\n');
        }
        if (request.excerpt() != null && !request.excerpt().isBlank()) {
            prompt.append("【论文原文片段（用户本次输入）】\n")
                    .append(request.excerpt()).append('\n');
        }
        prompt.append("""

                请根据以上材料生成严格 JSON。要求：
                - priorities 针对本次评审建议或原文片段，逐条可执行、可核对；不要泛泛而谈。
                - reviewResponse 只针对评审建议生成逐条回复草稿，不虚构"已完成"；用"将修改/拟补充/已核对（仅当上下文确有依据）"。
                - EXCERPT_POLISH 的 suggestedRevision 必须是可复制到论文中的改写稿，保留事实、数字、引用与限定语；缺证据处用【需本人补充：…】。
                - 不输出 Markdown 围栏、不输出 JSON 之外的任何文字。
                """);
        return prompt.toString();
    }

    private String endpoint() {
        String trimmed = baseUrl.replaceAll("/+$", "");
        if (trimmed.endsWith("/chat/completions")) {
            return trimmed;
        }
        return trimmed + "/chat/completions";
    }

    private String stripCodeFence(String content) {
        String text = content == null ? "" : content.trim();
        if (text.startsWith("```")) {
            int firstLine = text.indexOf('\n');
            if (firstLine >= 0) {
                text = text.substring(firstLine + 1);
            }
            if (text.endsWith("```")) {
                text = text.substring(0, text.length() - 3);
            }
        }
        int first = text.indexOf('{');
        int last = text.lastIndexOf('}');
        if (first < 0 || last < first) {
            throw new AiProviderException("AI 没有返回 JSON 对象，请重试或检查模型能力");
        }
        return text.substring(first, last + 1).trim();
    }
}
