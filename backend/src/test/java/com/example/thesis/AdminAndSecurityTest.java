package com.example.thesis;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 管理员入口、后端角色校验、账号停用/重置令牌失效，以及重复审核/定稿边界。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminAndSecurityTest {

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
        jdbcTemplate.update("DELETE FROM ai_guidance_record");
        jdbcTemplate.update("DELETE FROM defense_application");
        jdbcTemplate.update("DELETE FROM thesis_draft");
        jdbcTemplate.update("DELETE FROM repo_binding");
        jdbcTemplate.update("DELETE FROM design_review");
        jdbcTemplate.update("DELETE FROM weekly_report");
        jdbcTemplate.update("DELETE FROM artifact");
        jdbcTemplate.update("DELETE FROM project WHERE id NOT IN (1, 2)");
        jdbcTemplate.update("DELETE FROM sys_user WHERE id NOT IN (1, 2, 3, 100)");
        deleteRecursively(Paths.get(uploadDir));
    }

    @Test
    void adminLoginAndUserListNeverExposeCredentialFields() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", "admin", "password", "123456"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.role").value("ADMIN"))
                .andExpect(jsonPath("$.data.user.realName").value("系统管理员"))
                .andExpect(jsonPath("$.data.user.passwordHash").doesNotExist())
                .andReturn();
        String adminToken = tokenOf(result);

        MvcResult users = mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data[0].username").value("stu001"))
                .andExpect(jsonPath("$.data[0].enabled").value(true))
                .andExpect(jsonPath("$.data[0].projectId").value(1))
                .andExpect(jsonPath("$.data[2].studentCount").value(2))
                .andExpect(jsonPath("$.data[3].username").value("admin"))
                .andExpect(jsonPath("$.data[3].role").value("ADMIN"))
                .andReturn();
        String body = users.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertFalse(body.contains("passwordHash"));
        assertFalse(body.contains("$2b$"));
        assertFalse(body.contains("tokenVersion"));
    }

    @Test
    void adminApiIsServerSideRoleRestrictedAndRequiresLogin() throws Exception {
        mockMvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isUnauthorized());

        String studentToken = login("stu001", "123456");
        String advisorToken = login("tea001", "123456");
        for (String token : new String[]{studentToken, advisorToken}) {
            mockMvc.perform(get("/api/admin/users").header("Authorization", bearer(token)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("当前账号无权访问管理员接口"));
            mockMvc.perform(get("/api/admin/projects").header("Authorization", bearer(token)))
                    .andExpect(status().isForbidden());
        }

        String adminToken = login("admin", "123456");
        mockMvc.perform(get("/api/student/project").header("Authorization", bearer(adminToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("当前账号无权访问学生接口"));
        mockMvc.perform(get("/api/advisor/students").header("Authorization", bearer(adminToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("当前账号无权访问导师接口"));
        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("ADMIN"));
    }

    @Test
    void adminCreatesAccountsAndProjectThenUsersSeeScopedData() throws Exception {
        String adminToken = login("admin", "123456");
        long studentId = createUser(adminToken, "adm_stu", "测试学生甲", "STUDENT", "StuPass#1");
        long advisorId = createUser(adminToken, "adm_tea", "测试导师甲", "ADVISOR", "TeaPass#1");

        String studentToken = login("adm_stu", "StuPass#1");
        String advisorToken = login("adm_tea", "TeaPass#1");
        long projectId = createProject(adminToken, "管理员创建的课题", studentId, advisorId, "软件工程");

        mockMvc.perform(get("/api/student/project").header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.projectId").value(projectId))
                .andExpect(jsonPath("$.data.title").value("管理员创建的课题"))
                .andExpect(jsonPath("$.data.advisor.username").value("adm_tea"))
                .andExpect(jsonPath("$.data.projectInfo.major").value("软件工程"))
                .andExpect(jsonPath("$.data.completedStepCount").value(0));

        mockMvc.perform(get("/api/advisor/students").header("Authorization", bearer(advisorToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.studentCount").value(1))
                .andExpect(jsonPath("$.data.students[0].studentId").value(studentId))
                .andExpect(jsonPath("$.data.students[0].username").value("adm_stu"))
                .andExpect(jsonPath("$.data.students[0].title").value("管理员创建的课题"));

        mockMvc.perform(get("/api/admin/users").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[4].username").value("adm_stu"))
                .andExpect(jsonPath("$.data[4].projectId").value(projectId))
                .andExpect(jsonPath("$.data[4].advisorName").value("测试导师甲"))
                .andExpect(jsonPath("$.data[5].studentCount").value(1));

        Map<String, Object> update = projectPayload("更新后的课题名称", studentId, advisorId, "计算机科学与技术");
        update.put("researchDirection", "软件工程与验证");
        update.put("keywords", "管理员；课题；验证");
        mockMvc.perform(put("/api/admin/projects/" + projectId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("更新后的课题名称"))
                .andExpect(jsonPath("$.data.major").value("计算机科学与技术"))
                .andExpect(jsonPath("$.data.researchDirection").value("软件工程与验证"));

        mockMvc.perform(get("/api/student/project").header("Authorization", bearer(studentToken)))
                .andExpect(jsonPath("$.data.title").value("更新后的课题名称"))
                .andExpect(jsonPath("$.data.projectInfo.keywords").value("管理员；课题；验证"));

        // 即使绕过服务层直接写库，唯一索引也兜底“一个学生一个当前课题”。
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update("""
                INSERT INTO project (title, student_id, advisor_id) VALUES (?, ?, ?)
                """, "重复课题", studentId, advisorId));
    }

    @Test
    void adminValidatesAccountInputAndDuplicateUsername() throws Exception {
        String adminToken = login("admin", "123456");
        Map<String, Object> weak = new LinkedHashMap<>();
        weak.put("username", "new_stu");
        weak.put("password", "123");
        weak.put("realName", "新同学");
        weak.put("role", "STUDENT");
        mockMvc.perform(post("/api/admin/users").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(weak)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("密码长度需为 6–100 位"));

        Map<String, Object> invalidRole = new LinkedHashMap<>(weak);
        invalidRole.put("password", "123456");
        invalidRole.put("role", "ADMIN");
        mockMvc.perform(post("/api/admin/users").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(invalidRole)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("只能创建学生或导师账号"));

        invalidRole.put("username", "bad name!");
        invalidRole.put("role", "STUDENT");
        mockMvc.perform(post("/api/admin/users").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(invalidRole)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("用户名需为")));

        invalidRole.put("username", "stu001");
        mockMvc.perform(post("/api/admin/users").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(invalidRole)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("用户名已存在"));
    }

    @Test
    void profileEditAndPasswordResetInvalidateOldCredentials() throws Exception {
        String adminToken = login("admin", "123456");
        long userId = createUser(adminToken, "reset_stu", "原名", "STUDENT", "OldPass1");
        String oldToken = login("reset_stu", "OldPass1");

        mockMvc.perform(put("/api/admin/users/" + userId).header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("realName", "更新后的姓名"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.realName").value("更新后的姓名"));
        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(oldToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.realName").value("更新后的姓名"));

        MvcResult reset = mockMvc.perform(post("/api/admin/users/" + userId + "/reset-password")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("newPassword", "NewPass2"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("reset_stu"))
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andReturn();
        String resetBody = reset.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertFalse(resetBody.contains("NewPass2"));
        assertFalse(resetBody.contains("$2"));

        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(oldToken)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", "reset_stu", "password", "OldPass1"))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", "reset_stu", "password", "NewPass2"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.realName").value("更新后的姓名"));

        String storedHash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM sys_user WHERE id = ?", String.class, userId);
        assertNotEquals("NewPass2", storedHash);
        assertTrue(storedHash.startsWith("$2"));
    }

    @Test
    void disableInvalidatesExistingTokenEvenAfterReenable() throws Exception {
        String adminToken = login("admin", "123456");
        long userId = createUser(adminToken, "disable_stu", "停用测试", "STUDENT", "Pass1234");
        String oldToken = login("disable_stu", "Pass1234");

        mockMvc.perform(post("/api/admin/users/" + userId + "/status")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("enabled", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));
        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(oldToken)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", "disable_stu", "password", "Pass1234"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("账号已停用，请联系管理员"));

        mockMvc.perform(post("/api/admin/users/" + userId + "/status")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("enabled", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(true));
        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(oldToken)))
                .andExpect(status().isUnauthorized());
        String newToken = login("disable_stu", "Pass1234");
        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(newToken)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/admin/users/100/status")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("enabled", false))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("不能停用当前登录的管理员账号"));
    }

    @Test
    void reassigningAdvisorImmediatelyRevokesOldAdvisorAccess() throws Exception {
        String adminToken = login("admin", "123456");
        long oldAdvisorId = createUser(adminToken, "reassign_tea_a", "原导师", "ADVISOR", "Pass1234");
        long newAdvisorId = createUser(adminToken, "reassign_tea_b", "新导师", "ADVISOR", "Pass1234");
        long studentId = createUser(adminToken, "reassign_stu", "改派学生", "STUDENT", "Pass1234");
        long projectId = createProject(adminToken, "改派验证课题", studentId, oldAdvisorId, "软件工程");

        String oldAdvisorToken = login("reassign_tea_a", "Pass1234");
        String newAdvisorToken = login("reassign_tea_b", "Pass1234");
        mockMvc.perform(get("/api/advisor/students/" + projectId)
                        .header("Authorization", bearer(oldAdvisorToken)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/advisor/students").header("Authorization", bearer(oldAdvisorToken)))
                .andExpect(jsonPath("$.data.studentCount").value(1));

        mockMvc.perform(put("/api/admin/projects/" + projectId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(projectPayload("改派验证课题", studentId, newAdvisorId, "软件工程"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.advisor.username").value("reassign_tea_b"));

        mockMvc.perform(get("/api/advisor/students/" + projectId)
                        .header("Authorization", bearer(oldAdvisorToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("无权查看该学生"));
        mockMvc.perform(get("/api/advisor/students").header("Authorization", bearer(oldAdvisorToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.studentCount").value(0));
        mockMvc.perform(get("/api/advisor/students/" + projectId)
                        .header("Authorization", bearer(newAdvisorToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.student.username").value("reassign_stu"));
        mockMvc.perform(get("/api/advisor/students").header("Authorization", bearer(newAdvisorToken)))
                .andExpect(jsonPath("$.data.studentCount").value(1))
                .andExpect(jsonPath("$.data.students[0].projectId").value(projectId));
    }

    @Test
    void projectInputRejectsWrongRolesDisabledAccountsAndDuplicates() throws Exception {
        String adminToken = login("admin", "123456");
        long advisorA = createUser(adminToken, "proj_tea_a", "项目导师甲", "ADVISOR", "Pass1234");
        long advisorB = createUser(adminToken, "proj_tea_b", "项目导师乙", "ADVISOR", "Pass1234");
        long studentA = createUser(adminToken, "proj_stu_a", "项目学生甲", "STUDENT", "Pass1234");
        long studentB = createUser(adminToken, "proj_stu_b", "项目学生乙", "STUDENT", "Pass1234");
        long projectA = createProject(adminToken, "项目甲课题", studentA, advisorA, "软件工程");

        mockMvc.perform(post("/api/admin/projects").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(projectPayload("重复学生课题", studentA, advisorB, "软件工程"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("该学生已有课题，一个学生只能有一个当前课题"));
        mockMvc.perform(post("/api/admin/projects").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(projectPayload("角色错误", advisorA, advisorB, "软件工程"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("所选用户不是学生账号"));
        mockMvc.perform(post("/api/admin/projects").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(projectPayload("角色错误", studentB, studentA, "软件工程"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("所选用户不是导师账号"));
        mockMvc.perform(post("/api/admin/projects").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(projectPayload("  ", studentB, advisorA, "软件工程"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("课题名称不能为空"));
        Map<String, Object> missing = projectPayload("不存在", 99999L, advisorA, "软件工程");
        mockMvc.perform(post("/api/admin/projects").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(missing)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("学生账号不存在"));

        long projectB = createProject(adminToken, "项目乙课题", studentB, advisorB, "软件工程");
        mockMvc.perform(put("/api/admin/projects/" + projectB)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(projectPayload("冲突更新", studentA, advisorB, "软件工程"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("该学生已有课题，一个学生只能有一个当前课题"));

        mockMvc.perform(post("/api/admin/users/" + advisorA + "/status")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("enabled", false))))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/admin/projects/" + projectB)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(projectPayload("停用导师", studentB, advisorA, "软件工程"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("所选导师账号已停用，请先启用"));
        assertTrue(projectA > 0);
    }

    @Test
    void repeatedMaterialReviewIsRejected() throws Exception {
        String studentToken = login("stu001", "123456");
        String advisorToken = login("tea001", "123456");
        long artifactId = uploadArtifact(studentToken, "REQUIREMENT", "requirement.pdf");
        reviewArtifact(advisorToken, artifactId, "APPROVED")
                .andExpect(status().isOk());
        reviewArtifact(advisorToken, artifactId, "RETURNED")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("该材料已审核，请勿重复操作"));
        mockMvc.perform(get("/api/student/project").header("Authorization", bearer(studentToken)))
                .andExpect(jsonPath("$.data.steps[0].status").value("COMPLETED"));
    }

    @Test
    void designReviewRejectsRepeatsUntilMaterialsAreReapproved() throws Exception {
        String studentToken = login("stu001", "123456");
        String advisorToken = login("tea001", "123456");
        long requirementId = uploadArtifact(studentToken, "REQUIREMENT", "requirement.pdf");
        reviewArtifact(advisorToken, requirementId, "APPROVED").andExpect(status().isOk());
        long prototypeId = uploadArtifact(studentToken, "PROTOTYPE", "prototype.png");
        reviewArtifact(advisorToken, prototypeId, "APPROVED").andExpect(status().isOk());

        designReview(advisorToken, 1L, 80, "RETURN", "请补充接口设计")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roundNo").value(1));
        designReview(advisorToken, 1L, 90, "PASS", "未修改再次评审")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("设计评审已退回，请先修改并重新提交需求或原型"));

        long requirementV2 = uploadArtifact(studentToken, "REQUIREMENT", "requirement-v2.pdf");
        reviewArtifact(advisorToken, requirementV2, "APPROVED").andExpect(status().isOk());
        designReview(advisorToken, 1L, 92, "PASS", "修改后通过")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roundNo").value(2));
        designReview(advisorToken, 1L, 95, "PASS", "重复通过")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("设计评审已通过，如需重新评审请先重新提交并通过需求或原型"));
        mockMvc.perform(get("/api/student/project").header("Authorization", bearer(studentToken)))
                .andExpect(jsonPath("$.data.designReviews.length()").value(2))
                .andExpect(jsonPath("$.data.steps[2].status").value("COMPLETED"));
    }

    @Test
    void repeatedWeeklyAndThesisReviewsAreRejected() throws Exception {
        String studentToken = login("stu001", "123456");
        String advisorToken = login("tea001", "123456");

        long reportId = dataId(mockMvc.perform(post("/api/student/weekly-reports")
                        .header("Authorization", bearer(studentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("weekNo", 1, "content", "本周完成需求与原型。"))))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(post("/api/advisor/weekly-reports/" + reportId + "/review")
                        .header("Authorization", bearer(advisorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "REVIEWED", "comment", "已批阅"))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/advisor/weekly-reports/" + reportId + "/review")
                        .header("Authorization", bearer(advisorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "RETURNED", "comment", "重复批阅"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("该周报已批阅，请勿重复操作"));

        long draftId = submitThesis(studentToken, 12);
        reviewThesis(advisorToken, draftId, "APPROVED").andExpect(status().isOk());
        reviewThesis(advisorToken, draftId, "RETURNED")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("该论文稿件已审阅，请勿重复操作"));
        mockMvc.perform(post("/api/student/thesis-drafts/" + draftId + "/finalize")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/student/thesis-drafts/" + draftId + "/finalize")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("该稿件状态已变化，请刷新后重试"));
    }

    @Test
    void onlyLatestApprovedDraftCanBeFinalized() throws Exception {
        String studentToken = login("stu001", "123456");
        String advisorToken = login("tea001", "123456");
        long draftV1 = submitThesis(studentToken, 10);
        reviewThesis(advisorToken, draftV1, "APPROVED").andExpect(status().isOk());
        long draftV2 = submitThesis(studentToken, 8);
        mockMvc.perform(post("/api/student/thesis-drafts/" + draftV1 + "/finalize")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("只有最新版本的已通过稿件可以定稿"));
        reviewThesis(advisorToken, draftV2, "APPROVED").andExpect(status().isOk());
        mockMvc.perform(post("/api/student/thesis-drafts/" + draftV1 + "/finalize")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/student/thesis-drafts/" + draftV2 + "/finalize")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versionNo").value(2))
                .andExpect(jsonPath("$.data.finalized").value(true));
        Integer finalizedCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM thesis_draft WHERE project_id = 1 AND final_flag = TRUE",
                Integer.class);
        assertTrue(finalizedCount != null && finalizedCount == 1);
    }

    @Test
    void defensePendingLocksThesisAndReturnUnlocksForNewVersion() throws Exception {
        String studentToken = login("stu001", "123456");
        String advisorToken = login("tea001", "123456");
        long draftV1 = submitThesis(studentToken, 9);
        reviewThesis(advisorToken, draftV1, "APPROVED").andExpect(status().isOk());
        mockMvc.perform(post("/api/student/thesis-drafts/" + draftV1 + "/finalize")
                        .header("Authorization", bearer(studentToken))).andExpect(status().isOk());
        long applicationId = dataId(mockMvc.perform(post("/api/student/defense-application")
                        .header("Authorization", bearer(studentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("applicationNote", "申请答辩"))))
                .andExpect(status().isOk()).andReturn());

        uploadThesis(studentToken, 5)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("答辩申请审核中，论文稿件已锁定"));
        mockMvc.perform(post("/api/advisor/defense-applications/" + applicationId + "/review")
                        .header("Authorization", bearer(advisorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "RETURNED", "comment", "请补充答辩准备材料"))))
                .andExpect(status().isOk());

        long draftV2 = submitThesis(studentToken, 6);
        reviewThesis(advisorToken, draftV2, "APPROVED").andExpect(status().isOk());
        mockMvc.perform(post("/api/student/thesis-drafts/" + draftV2 + "/finalize")
                        .header("Authorization", bearer(studentToken))).andExpect(status().isOk());
        mockMvc.perform(post("/api/student/defense-application")
                        .header("Authorization", bearer(studentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("applicationNote", "已补充，重新申请"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.data.thesisVersionNo").value(2));
    }

    @Test
    void repeatedDefenseReviewAndResultAreRejected() throws Exception {
        String studentToken = login("stu001", "123456");
        String advisorToken = login("tea001", "123456");
        long draftId = submitThesis(studentToken, 9);
        reviewThesis(advisorToken, draftId, "APPROVED").andExpect(status().isOk());
        mockMvc.perform(post("/api/student/thesis-drafts/" + draftId + "/finalize")
                        .header("Authorization", bearer(studentToken))).andExpect(status().isOk());
        long applicationId = dataId(mockMvc.perform(post("/api/student/defense-application")
                        .header("Authorization", bearer(studentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("applicationNote", "申请答辩"))))
                .andExpect(status().isOk()).andReturn());

        mockMvc.perform(post("/api/advisor/defense-applications/" + applicationId + "/review")
                        .header("Authorization", bearer(advisorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "APPROVED", "comment", "通过审查"))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/advisor/defense-applications/" + applicationId + "/review")
                        .header("Authorization", bearer(advisorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "RETURNED", "comment", "重复审核"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("该答辩申请已处理，请勿重复操作"));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("defenseDate", "2026-06-01T09:00:00");
        result.put("location", "软件学院 301");
        result.put("committee", "王老师、李老师");
        result.put("score", 88);
        result.put("result", "PASS");
        result.put("comment", "答辩通过");
        mockMvc.perform(post("/api/advisor/defense-applications/" + applicationId + "/result")
                        .header("Authorization", bearer(advisorToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(result)))
                .andExpect(status().isOk());
        result.put("result", "FAIL");
        mockMvc.perform(post("/api/advisor/defense-applications/" + applicationId + "/result")
                        .header("Authorization", bearer(advisorToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(result)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("答辩结果已录入，请勿重复操作"));
        mockMvc.perform(get("/api/student/project").header("Authorization", bearer(studentToken)))
                .andExpect(jsonPath("$.data.defenseApplication.result").value("PASS"));
    }

    @Test
    void staleFinalizationCannotPassQualificationReview() throws Exception {
        String studentToken = login("stu001", "123456");
        String advisorToken = login("tea001", "123456");
        long draftId = submitThesis(studentToken, 9);
        reviewThesis(advisorToken, draftId, "APPROVED").andExpect(status().isOk());
        mockMvc.perform(post("/api/student/thesis-drafts/" + draftId + "/finalize")
                        .header("Authorization", bearer(studentToken))).andExpect(status().isOk());
        long applicationId = dataId(mockMvc.perform(post("/api/student/defense-application")
                        .header("Authorization", bearer(studentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("applicationNote", "申请答辩"))))
                .andExpect(status().isOk()).andReturn());

        jdbcTemplate.update("UPDATE thesis_draft SET final_flag = FALSE WHERE id = ?", draftId);
        mockMvc.perform(post("/api/advisor/defense-applications/" + applicationId + "/review")
                        .header("Authorization", bearer(advisorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "APPROVED", "comment", "通过审查"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("定稿版本已失效，请学生重新提交答辩申请"));
        String applicationStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM defense_application WHERE id = ?", String.class, applicationId);
        assertTrue("SUBMITTED".equals(applicationStatus));
    }

    private long createUser(String adminToken, String username, String realName,
                            String role, String password) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", username);
        body.put("password", password);
        body.put("realName", realName);
        body.put("role", role);
        MvcResult result = mockMvc.perform(post("/api/admin/users")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andReturn();
        return dataId(result);
    }

    private long createProject(String adminToken, String title, long studentId,
                               long advisorId, String major) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/admin/projects")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(projectPayload(title, studentId, advisorId, major))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value(title.trim()))
                .andReturn();
        return dataId(result);
    }

    private Map<String, Object> projectPayload(String title, long studentId,
                                               long advisorId, String major) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("studentId", studentId);
        body.put("advisorId", advisorId);
        body.put("major", major);
        body.put("researchDirection", "软件工程与系统");
        body.put("topicSource", "教师科研");
        body.put("keywords", "过程管理；权限");
        body.put("description", "管理员课题维护的自动化验证数据");
        body.put("thesisType", "设计");
        return body;
    }

    private long uploadArtifact(String token, String type, String fileName) throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", fileName, MediaType.APPLICATION_OCTET_STREAM_VALUE,
                "artifact body".getBytes(StandardCharsets.UTF_8));
        MvcResult result = mockMvc.perform(multipart("/api/student/artifacts")
                        .file(file).param("type", type)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn();
        return dataId(result);
    }

    private ResultActions reviewArtifact(String advisorToken, long artifactId, String status) throws Exception {
        return mockMvc.perform(post("/api/advisor/artifacts/" + artifactId + "/review")
                .header("Authorization", bearer(advisorToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("status", status, "feedback", "审核意见", "score", 90))));
    }

    private ResultActions designReview(String advisorToken, long projectId, int score,
                                       String result, String comment) throws Exception {
        return mockMvc.perform(post("/api/advisor/projects/" + projectId + "/design-review")
                .header("Authorization", bearer(advisorToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("score", score, "result", result, "comment", comment))));
    }

    private ResultActions uploadThesis(String studentToken, int similarityRate) throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "thesis.pdf", MediaType.APPLICATION_PDF_VALUE,
                "thesis body".getBytes(StandardCharsets.UTF_8));
        return mockMvc.perform(multipart("/api/student/thesis-drafts")
                .file(file).param("title", "边界验证论文")
                .param("similarityRate", String.valueOf(similarityRate))
                .header("Authorization", bearer(studentToken)));
    }

    private long submitThesis(String studentToken, int similarityRate) throws Exception {
        MvcResult result = uploadThesis(studentToken, similarityRate)
                .andExpect(status().isOk()).andReturn();
        return dataId(result);
    }

    private ResultActions reviewThesis(String advisorToken, long draftId, String status) throws Exception {
        return mockMvc.perform(post("/api/advisor/thesis-drafts/" + draftId + "/review")
                .header("Authorization", bearer(advisorToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("status", status, "comment", "审阅意见", "score", 88))));
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return tokenOf(result);
    }

    private String tokenOf(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("data").path("token").asText();
    }

    private long dataId(MvcResult result) throws Exception {
        JsonNode body = objectMapper.readTree(
                result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return body.path("data").path("id").asLong();
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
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
