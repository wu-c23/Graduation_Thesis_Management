package com.example.thesis;

import com.example.thesis.dto.AiAdviceDraft;
import com.example.thesis.service.ai.AiPromptRequest;
import com.example.thesis.service.ai.AiProviderException;
import com.example.thesis.service.ai.OpenAiCompatibleClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 用本机临时 HTTP 服务器验证真实 OpenAI 兼容协议的请求/响应适配，不访问外网、不使用真实密钥。
 */
class OpenAiCompatibleClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private HttpServer server;
    private final AtomicReference<String> lastAuth = new AtomicReference<>();
    private final AtomicReference<String> lastPath = new AtomicReference<>();
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private final AtomicInteger responseStatus = new AtomicInteger(200);
    private final AtomicReference<String> responseContent = new AtomicReference<>("");
    private String baseUrl;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            lastAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            lastPath.set(exchange.getRequestURI().getPath());
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            Map<String, Object> message = Map.of("role", "assistant", "content", responseContent.get());
            Map<String, Object> body = Map.of("choices", java.util.List.of(Map.of("message", message)));
            byte[] bytes = objectMapper.writeValueAsBytes(body);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(responseStatus.get(), bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void blankApiKeyMeansDemoModeAndNeverClaimsConfigured() {
        OpenAiCompatibleClient client = new OpenAiCompatibleClient(baseUrl, "  ", "test-model", 10, objectMapper);
        assertFalse(client.isConfigured());
        assertThrows(AiProviderException.class, () -> client.generate(prompt()));
    }

    @Test
    void sendsOpenAiCompatibleRequestAndParsesFencedStructuredAdvice() throws Exception {
        String adviceJson = objectMapper.writeValueAsString(Map.of(
                "summary", "总览：按评审意见先补实验对比，再收敛研究目标。",
                "priorities", java.util.List.of(Map.of(
                        "level", "高",
                        "issue", "对比实验不足",
                        "suggestion", "补充基线与消融实验表",
                        "location", "实验设计与结果")),
                "suggestedRevision", "建议在实验章增加与基线的定量对比，缺数据处【需本人补充：实验结果】。",
                "reviewResponse", java.util.List.of("针对对比实验不足：将在实验章补充基线与消融表。"),
                "checklist", java.util.List.of("核对实验数据与图表", "请导师复核修改")));
        responseContent.set("```json\n" + adviceJson + "\n```");
        OpenAiCompatibleClient client = new OpenAiCompatibleClient(
                baseUrl, "sk-local-test-secret", "test-model", 10, objectMapper);
        AiPromptRequest prompt = prompt();

        AiAdviceDraft draft = client.generate(prompt);

        assertNotNull(draft);
        assertEquals("总览：按评审意见先补实验对比，再收敛研究目标。", draft.summary());
        assertEquals(1, draft.priorities().size());
        assertEquals("高", draft.priorities().get(0).level());
        assertEquals(1, draft.reviewResponse().size());
        assertEquals("/v1/chat/completions", lastPath.get());
        assertEquals("Bearer sk-local-test-secret", lastAuth.get());

        JsonNode sent = objectMapper.readTree(lastBody.get());
        assertEquals("test-model", sent.path("model").asText());
        assertEquals("system", sent.path("messages").get(0).path("role").asText());
        String system = sent.path("messages").get(0).path("content").asText();
        assertTrue(system.contains("不得编造实验数据"));
        assertTrue(system.contains("只输出一个 JSON 对象"));
        String user = sent.path("messages").get(1).path("content").asText();
        assertTrue(user.contains("图书管理系统"));
        assertTrue(user.contains("请补充与基线的对比实验"));
        assertTrue(user.contains("学生补充目标"));
        assertTrue(user.contains("EXCERPT_POLISH"));
    }

    @Test
    void httpErrorAndMalformedContentAreReportedSafely() throws Exception {
        responseStatus.set(401);
        responseContent.set("{\"error\":{\"message\":\"invalid key\"}}");
        OpenAiCompatibleClient client = new OpenAiCompatibleClient(
                baseUrl, "sk-local-test-secret", "test-model", 10, objectMapper);
        AiProviderException httpError = assertThrows(AiProviderException.class, () -> client.generate(prompt()));
        assertTrue(httpError.getMessage().contains("HTTP 401"));
        assertFalse(httpError.getMessage().contains("sk-local-test-secret"));

        responseStatus.set(200);
        responseContent.set("这不是 JSON，而是模型自由发挥的文本。");
        AiProviderException formatError = assertThrows(AiProviderException.class, () -> client.generate(prompt()));
        assertTrue(formatError.getMessage().contains("JSON") || formatError.getMessage().contains("结构化"));
        assertFalse(formatError.getMessage().contains("sk-local-test-secret"));
    }

    private AiPromptRequest prompt() {
        Map<String, String> context = new LinkedHashMap<>();
        context.put("title", "图书管理系统");
        return new AiPromptRequest(
                "EXCERPT_POLISH", "论文片段润色", "图书管理系统",
                "课题题目：图书管理系统\n专业：软件工程\n关键词：借阅；权限",
                "请补充与基线的对比实验，并说明消融设计。", "本文实现了图书借阅功能。", "突出创新点");
    }
}
