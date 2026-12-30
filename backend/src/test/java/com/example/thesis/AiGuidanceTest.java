package com.example.thesis;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * v2.1 AI 论文助手：角色边界、按评审建议改进、片段润色、输入校验与历史隔离。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AiGuidanceTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM ai_guidance_record");
    }

    @Test
    void statusIsStudentOnlyAndDefaultsToExplicitDemoMode() throws Exception {
        String studentToken = login("stu001", "123456");
        mockMvc.perform(get("/api/student/ai/status").header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.liveModel").value(false))
                .andExpect(jsonPath("$.data.mode").value("DEMO"))
                .andExpect(jsonPath("$.data.provider").value("local-demo"))
                .andExpect(jsonPath("$.data.model").value("thesis-coach-demo"))
                .andExpect(jsonPath("$.data.notice", containsString("未配置 AI_API_KEY")))
                .andExpect(jsonPath("$.data.notice", containsString("未调用外部大模型")))
                .andExpect(jsonPath("$.data.reviewModeLabel").value("按评审建议改进"))
                .andExpect(jsonPath("$.data.polishModeLabel").value("论文片段润色"))
                .andExpect(jsonPath("$.data.maxReviewChars").value(6000))
                .andExpect(jsonPath("$.data.maxExcerptChars").value(6000));

        mockMvc.perform(get("/api/student/ai/status"))
                .andExpect(status().isUnauthorized());
        String advisorToken = login("tea001", "123456");
        mockMvc.perform(get("/api/student/ai/status").header("Authorization", bearer(advisorToken)))
                .andExpect(status().isForbidden());
        String adminToken = login("admin", "123456");
        mockMvc.perform(get("/api/student/ai/status").header("Authorization", bearer(adminToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    void reviewAdviceIsStructuredPersistedAndRestoredFromHistory() throws Exception {
        String token = login("stu001", "123456");
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("mode", "REVIEW_ADVICE");
        request.put("reviewComments",
                "1. 研究目标不够聚焦，需要明确核心问题。\n2. 对比实验和消融设计不充分，缺少基线与评价指标。");
        request.put("excerpt", "本课题研究图书管理系统的设计与实现，希望提升借阅效率。");
        request.put("goal", "突出创新点，修改计划要能执行");

        MvcResult generated = mockMvc.perform(post("/api/student/ai/advice")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").isNumber())
                .andExpect(jsonPath("$.data.mode").value("REVIEW_ADVICE"))
                .andExpect(jsonPath("$.data.modeLabel").value("按评审建议改进"))
                .andExpect(jsonPath("$.data.summary", containsString("图书管理系统")))
                .andExpect(jsonPath("$.data.priorities", hasSize(2)))
                .andExpect(jsonPath("$.data.priorities[0].issue", containsString("研究目标")))
                .andExpect(jsonPath("$.data.priorities[0].suggestion", containsString("研究目标")))
                .andExpect(jsonPath("$.data.priorities[1].location").value("实验设计与结果"))
                .andExpect(jsonPath("$.data.reviewResponse", hasSize(2)))
                .andExpect(jsonPath("$.data.reviewResponse[0]", containsString("将")))
                .andExpect(jsonPath("$.data.checklist", hasSize(3)))
                .andExpect(jsonPath("$.data.suggestedRevision", containsString("本地演示模式")))
                .andExpect(jsonPath("$.data.provider").value("local-demo"))
                .andExpect(jsonPath("$.data.model").value("thesis-coach-demo"))
                .andExpect(jsonPath("$.data.notice", containsString("规则化模板")))
                .andExpect(jsonPath("$.data.createdAt").exists())
                .andExpect(jsonPath("$.data.reviewComments", containsString("对比实验")))
                .andExpect(jsonPath("$.data.goal").value("突出创新点，修改计划要能执行"))
                .andReturn();
        JsonNode generatedBody = objectMapper.readTree(
                generated.getResponse().getContentAsString(StandardCharsets.UTF_8));
        long id = generatedBody.path("data").path("id").asLong();

        mockMvc.perform(get("/api/student/ai/history").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].id").value(id))
                .andExpect(jsonPath("$.data[0].priorities", hasSize(2)))
                .andExpect(jsonPath("$.data[0].summary", containsString("图书管理系统")));
        Integer persisted = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ai_guidance_record WHERE id = ? AND student_id = 1 AND project_id = 1",
                Integer.class, id);
        org.junit.jupiter.api.Assertions.assertEquals(1, persisted);
    }

    @Test
    void polishModeRequiresRealExcerptAndProducesScaffoldAndChecklist() throws Exception {
        String token = login("stu001", "123456");
        Map<String, Object> request = Map.of(
                "mode", "EXCERPT_POLISH",
                "excerpt", "本文设计并实现图书管理系统，采用 Spring Boot 与 Vue，提供借阅、归还和查询功能，提升了管理效率。");
        mockMvc.perform(post("/api/student/ai/advice")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.modeLabel").value("论文片段润色"))
                .andExpect(jsonPath("$.data.priorities.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.suggestedRevision", containsString("不是大模型润色稿")))
                .andExpect(jsonPath("$.data.suggestedRevision", containsString("需本人补充")))
                .andExpect(jsonPath("$.data.reviewResponse.length()").value(0))
                .andExpect(jsonPath("$.data.checklist", hasSize(4)));
    }

    @Test
    void invalidInputsReturnActionableFourHundredMessages() throws Exception {
        String token = login("stu001", "123456");
        mockMvc.perform(post("/api/student/ai/advice")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"REVIEW_ADVICE\",\"reviewComments\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("请先粘贴评审/答辩建议，再生成改进方案"));

        mockMvc.perform(post("/api/student/ai/advice")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"EXCERPT_POLISH\",\"excerpt\":\"太短\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("请提供需要润色的论文片段（至少 10 个字）"));

        mockMvc.perform(post("/api/student/ai/advice")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"AUTO_DO_HOMEWORK\",\"reviewComments\":\"任何意见\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("仅支持 REVIEW_ADVICE")));

        String tooLong = "重复的建议。".repeat(1001);
        Map<String, Object> request = Map.of("mode", "REVIEW_ADVICE", "reviewComments", tooLong);
        mockMvc.perform(post("/api/student/ai/advice")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("不能超过 6000 字")));
    }

    @Test
    void historyIsIsolatedBetweenStudents() throws Exception {
        String first = login("stu001", "123456");
        String second = login("stu002", "123456");
        mockMvc.perform(post("/api/student/ai/advice")
                        .header("Authorization", bearer(first))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"REVIEW_ADVICE\",\"reviewComments\":\"需要补充需求分析的证据。\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/student/ai/history").header("Authorization", bearer(first)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)));
        mockMvc.perform(get("/api/student/ai/history").header("Authorization", bearer(second)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(0)));
        String advisorToken = login("tea001", "123456");
        mockMvc.perform(get("/api/student/ai/history").header("Authorization", bearer(advisorToken)))
                .andExpect(status().isForbidden());
    }

    private String login(String username, String password) throws Exception {
        Map<String, String> credentials = new LinkedHashMap<>();
        credentials.put("username", username);
        credentials.put("password", password);
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(credentials)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(
                result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return body.path("data").path("token").asText();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
