package com.example.thesis;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 论文稿件版本化审阅、定稿、答辩申请与结果录入的端到端测试。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ThesisAndDefenseTest {

    private static final String PASSWORD_HASH =
            "$2b$10$TGJuZlTcc4.6SZP/6tevzepENGEd.fKQB4ePo8T0aykucgfpxUFdi";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Value("${app.upload.dir}")
    private String uploadDir;

    @AfterEach
    void cleanUp() throws IOException {
        jdbcTemplate.update("DELETE FROM defense_application");
        jdbcTemplate.update("DELETE FROM thesis_draft");
        jdbcTemplate.update("DELETE FROM project WHERE id = 3");
        jdbcTemplate.update("DELETE FROM sys_user WHERE id IN (4, 5)");
        deleteRecursively(Paths.get(uploadDir));
    }

    @Test
    void studentSubmitsThesisDraftAndSeesSummary() throws Exception {
        String token = login("stu001", "123456");
        submitDraft(token, "毕业论文初稿", 18, "论文初稿.pdf")
                .andExpect(jsonPath("$.data.versionNo").value(1))
                .andExpect(jsonPath("$.data.title").value("毕业论文初稿"))
                .andExpect(jsonPath("$.data.fileName").value("论文初稿.pdf"))
                .andExpect(jsonPath("$.data.similarityRate").value(18))
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.data.finalized").value(false));

        mockMvc.perform(get("/api/student/project").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.projectInfo.major").value("软件工程"))
                .andExpect(jsonPath("$.data.thesisDrafts.length()").value(1))
                .andExpect(jsonPath("$.data.thesisSummary.status").value("IN_REVIEW"))
                .andExpect(jsonPath("$.data.thesisSummary.versionCount").value(1))
                .andExpect(jsonPath("$.data.thesisSummary.latestVersion").value(1))
                .andExpect(jsonPath("$.data.thesisSummary.finalVersion").doesNotExist())
                .andExpect(jsonPath("$.data.defenseApplication").doesNotExist());

        String advisorToken = login("tea001", "123456");
        mockMvc.perform(get("/api/advisor/students").header("Authorization", bearer(advisorToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pendingThesisCount").value(1))
                .andExpect(jsonPath("$.data.students[0].thesisStatus").value("IN_REVIEW"))
                .andExpect(jsonPath("$.data.students[0].thesisStatusLabel").value("待审阅"))
                .andExpect(jsonPath("$.data.students[0].latestThesisVersion").value(1));
    }

    @Test
    void duplicatePendingDraftIsRejected() throws Exception {
        String token = login("stu001", "123456");
        submitDraft(token, "毕业论文初稿", 18, "论文初稿.pdf");

        MockMultipartFile file = new MockMultipartFile(
                "file", "论文二稿.pdf", "application/pdf", "second".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/student/thesis-drafts")
                        .file(file)
                        .param("title", "毕业论文二稿")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("论文稿件正在等待导师审阅，请勿重复提交"));
    }

    @Test
    void advisorReviewsAndStudentFinalizesThesis() throws Exception {
        String studentToken = login("stu001", "123456");
        String advisorToken = login("tea001", "123456");
        long draftId = submitDraftAndGetId(studentToken, "毕业论文初稿", 12, "论文初稿.pdf");

        mockMvc.perform(post("/api/advisor/thesis-drafts/" + draftId + "/review")
                        .header("Authorization", bearer(advisorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "APPROVED",
                                "comment", "结构完整，同意定稿",
                                "score", 91))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.score").value(91));

        mockMvc.perform(post("/api/student/thesis-drafts/" + draftId + "/finalize")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.finalized").value(true));

        mockMvc.perform(get("/api/student/project").header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.thesisSummary.status").value("FINALIZED"))
                .andExpect(jsonPath("$.data.thesisSummary.finalVersion").value(1))
                .andExpect(jsonPath("$.data.thesisSummary.finalSimilarityRate").value(12));

        mockMvc.perform(get("/api/advisor/students").header("Authorization", bearer(advisorToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.thesisFinalizedCount").value(1))
                .andExpect(jsonPath("$.data.students[0].thesisFinalized").value(true));
    }

    @Test
    void finalizeRequiresApprovalAndSimilarityWithinThreshold() throws Exception {
        String studentToken = login("stu001", "123456");
        String advisorToken = login("tea001", "123456");
        long draftId = submitDraftAndGetId(studentToken, "毕业论文初稿", 35, "论文初稿.pdf");

        mockMvc.perform(post("/api/student/thesis-drafts/" + draftId + "/finalize")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("只有导师审阅通过的版本可以定稿"));

        mockMvc.perform(post("/api/advisor/thesis-drafts/" + draftId + "/review")
                        .header("Authorization", bearer(advisorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "APPROVED",
                                "comment", "同意"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/student/thesis-drafts/" + draftId + "/finalize")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("查重率需不高于 30% 才能定稿"));
    }

    @Test
    void returnedDraftRequiresCommentAndCanResubmitNextVersion() throws Exception {
        String studentToken = login("stu001", "123456");
        String advisorToken = login("tea001", "123456");
        long draftId = submitDraftAndGetId(studentToken, "毕业论文初稿", 20, "论文初稿.pdf");

        mockMvc.perform(post("/api/advisor/thesis-drafts/" + draftId + "/review")
                        .header("Authorization", bearer(advisorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "RETURNED"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("退回时必须填写审阅意见"));

        mockMvc.perform(post("/api/advisor/thesis-drafts/" + draftId + "/review")
                        .header("Authorization", bearer(advisorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "RETURNED",
                                "comment", "请补充测试章节"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RETURNED"));

        submitDraft(studentToken, "毕业论文二稿", 15, "论文二稿.pdf")
                .andExpect(jsonPath("$.data.versionNo").value(2))
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"));

        mockMvc.perform(get("/api/student/project").header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.thesisSummary.versionCount").value(2))
                .andExpect(jsonPath("$.data.thesisSummary.latestVersion").value(2))
                .andExpect(jsonPath("$.data.thesisSummary.status").value("IN_REVIEW"));
    }

    @Test
    void newVersionInvalidatesPreviousFinalization() throws Exception {
        String studentToken = login("stu001", "123456");
        String advisorToken = login("tea001", "123456");
        long draftId = approveAndFinalize(studentToken, advisorToken, 12);

        mockMvc.perform(get("/api/student/project").header("Authorization", bearer(studentToken)))
                .andExpect(jsonPath("$.data.thesisSummary.status").value("FINALIZED"))
                .andExpect(jsonPath("$.data.thesisSummary.finalVersion").value(1));

        submitDraft(studentToken, "毕业论文修订稿", 10, "论文修订稿.pdf")
                .andExpect(jsonPath("$.data.versionNo").value(2));

        mockMvc.perform(get("/api/student/project").header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.thesisSummary.status").value("IN_REVIEW"))
                .andExpect(jsonPath("$.data.thesisSummary.finalVersion").doesNotExist())
                .andExpect(jsonPath("$.data.thesisDrafts[1].finalized").value(false));
        org.junit.jupiter.api.Assertions.assertTrue(draftId > 0);
    }

    @Test
    void defenseApplicationRequiresFinalizedThesis() throws Exception {
        String studentToken = login("stu001", "123456");
        mockMvc.perform(post("/api/student/defense-application")
                        .header("Authorization", bearer(studentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applicationNote\":\"已完成论文\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("论文定稿通过后才能申请答辩"));

        String advisorToken = login("tea001", "123456");
        approveAndFinalize(studentToken, advisorToken, 9);

        mockMvc.perform(post("/api/student/defense-application")
                        .header("Authorization", bearer(studentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applicationNote\":\"已完成论文，申请答辩\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.data.label").value("待审核"))
                .andExpect(jsonPath("$.data.thesisVersionNo").value(1));
    }

    @Test
    void advisorApprovesDefenseAndRecordsResult() throws Exception {
        String studentToken = login("stu001", "123456");
        String advisorToken = login("tea001", "123456");
        approveAndFinalize(studentToken, advisorToken, 9);
        long applicationId = applyForDefense(studentToken);

        mockMvc.perform(post("/api/advisor/defense-applications/" + applicationId + "/review")
                        .header("Authorization", bearer(advisorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "APPROVED",
                                "comment", "资格审查通过"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        mockMvc.perform(post("/api/advisor/defense-applications/" + applicationId + "/result")
                        .header("Authorization", bearer(advisorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "defenseDate", "2026-06-01T09:00:00",
                                "location", "软件学院 301",
                                "committee", "王老师（组长）、李老师、张老师",
                                "score", 88,
                                "result", "PASS",
                                "comment", "答辩表现良好"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.result").value("PASS"))
                .andExpect(jsonPath("$.data.score").value(88));

        mockMvc.perform(get("/api/student/project").header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.defenseApplication.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.defenseApplication.location").value("软件学院 301"));

        mockMvc.perform(get("/api/advisor/students").header("Authorization", bearer(advisorToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.defenseCompletedCount").value(1))
                .andExpect(jsonPath("$.data.pendingDefenseCount").value(0))
                .andExpect(jsonPath("$.data.students[0].defenseStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.data.students[0].defenseScore").value(88));

        // 资格审查通过后论文锁定，不能再提交新版本。
        MockMultipartFile file = new MockMultipartFile(
                "file", "论文终稿.pdf", "application/pdf", "locked".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/student/thesis-drafts")
                        .file(file)
                        .param("title", "毕业论文终稿")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("答辩资格审查已通过，论文稿件已锁定"));
    }

    @Test
    void returnedDefenseApplicationCanBeReapplied() throws Exception {
        String studentToken = login("stu001", "123456");
        String advisorToken = login("tea001", "123456");
        approveAndFinalize(studentToken, advisorToken, 9);
        long applicationId = applyForDefense(studentToken);

        mockMvc.perform(post("/api/advisor/defense-applications/" + applicationId + "/review")
                        .header("Authorization", bearer(advisorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "RETURNED",
                                "comment", "请补充答辩 PPT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RETURNED"));

        mockMvc.perform(post("/api/student/defense-application")
                        .header("Authorization", bearer(studentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applicationNote\":\"已补充答辩 PPT，重新申请\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.data.applicationNote").value("已补充答辩 PPT，重新申请"))
                .andExpect(jsonPath("$.data.advisorComment").doesNotExist());
    }

    @Test
    void thesisFileDownloadEnforcesOwnership() throws Exception {
        String studentToken = login("stu001", "123456");
        long draftId = submitDraftAndGetId(studentToken, "毕业论文初稿", 12, "论文初稿.pdf");

        mockMvc.perform(get("/api/files/thesis/" + draftId)
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(content().string("thesis body"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .header().string("Content-Disposition", containsString("filename")));

        String otherStudentToken = login("stu002", "123456");
        mockMvc.perform(get("/api/files/thesis/" + draftId)
                        .header("Authorization", bearer(otherStudentToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("无权下载该论文稿件"));
    }

    @Test
    void advisorCannotReviewAnotherAdvisorsDraft() throws Exception {
        String studentToken = login("stu001", "123456");
        long draftId = submitDraftAndGetId(studentToken, "毕业论文初稿", 12, "论文初稿.pdf");

        jdbcTemplate.update("""
                MERGE INTO sys_user (id, username, password_hash, real_name, role)
                KEY (id) VALUES (?, ?, ?, ?, ?)
                """, 4L, "tea002", PASSWORD_HASH, "赵老师", "ADVISOR");
        jdbcTemplate.update("""
                MERGE INTO sys_user (id, username, password_hash, real_name, role)
                KEY (id) VALUES (?, ?, ?, ?, ?)
                """, 5L, "stu003", PASSWORD_HASH, "周同学", "STUDENT");
        jdbcTemplate.update("""
                MERGE INTO project (id, title, student_id, advisor_id)
                KEY (id) VALUES (?, ?, ?, ?)
                """, 3L, "其他导师的课题", 5L, 4L);

        String otherAdvisorToken = login("tea002", "123456");
        mockMvc.perform(post("/api/advisor/thesis-drafts/" + draftId + "/review")
                        .header("Authorization", bearer(otherAdvisorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "APPROVED",
                                "comment", "越权审阅"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("无权审阅该论文稿件"));
    }

    private org.springframework.test.web.servlet.ResultActions submitDraft(
            String token,
            String title,
            Integer similarityRate,
            String fileName
    ) throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", fileName, "application/pdf", "thesis body".getBytes(StandardCharsets.UTF_8));
        return mockMvc.perform(multipart("/api/student/thesis-drafts")
                        .file(file)
                        .param("title", title)
                        .param("note", "初稿版本")
                        .param("similarityRate", String.valueOf(similarityRate))
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk());
    }

    private long submitDraftAndGetId(
            String token,
            String title,
            Integer similarityRate,
            String fileName
    ) throws Exception {
        MvcResult result = submitDraft(token, title, similarityRate, fileName).andReturn();
        JsonNode body = objectMapper.readTree(
                result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return body.path("data").path("id").asLong();
    }

    private long approveAndFinalize(
            String studentToken,
            String advisorToken,
            int similarityRate
    ) throws Exception {
        long draftId = submitDraftAndGetId(studentToken, "毕业论文初稿", similarityRate, "论文初稿.pdf");
        mockMvc.perform(post("/api/advisor/thesis-drafts/" + draftId + "/review")
                        .header("Authorization", bearer(advisorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "APPROVED",
                                "comment", "同意定稿",
                                "score", 90))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/student/thesis-drafts/" + draftId + "/finalize")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk());
        return draftId;
    }

    private long applyForDefense(String studentToken) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/student/defense-application")
                        .header("Authorization", bearer(studentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applicationNote\":\"已完成论文，申请答辩\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(
                result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return body.path("data").path("id").asLong();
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

    private void deleteRecursively(Path path) throws IOException {
        if (!Files.exists(path)) {
            return;
        }
        try (var stream = Files.walk(path)) {
            stream.sorted(Comparator.reverseOrder()).forEach(item -> {
                try {
                    Files.deleteIfExists(item);
                } catch (IOException ignored) {
                    // 清理失败不影响测试结果。
                }
            });
        }
    }
}
