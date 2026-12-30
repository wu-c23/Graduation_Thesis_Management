package com.example.thesis.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * AI 论文改进建议记录。输入与结构化建议属于学生本人的论文内容，仅本人可查。
 */
@TableName("ai_guidance_record")
public class AiGuidanceRecord {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long projectId;
    private Long studentId;
    private String mode;
    private String reviewComments;
    private String excerpt;
    private String goal;
    private String adviceJson;
    private String provider;
    private String model;
    private LocalDateTime createdAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getProjectId() { return projectId; }
    public void setProjectId(Long projectId) { this.projectId = projectId; }
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }
    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }
    public String getReviewComments() { return reviewComments; }
    public void setReviewComments(String reviewComments) { this.reviewComments = reviewComments; }
    public String getExcerpt() { return excerpt; }
    public void setExcerpt(String excerpt) { this.excerpt = excerpt; }
    public String getGoal() { return goal; }
    public void setGoal(String goal) { this.goal = goal; }
    public String getAdviceJson() { return adviceJson; }
    public void setAdviceJson(String adviceJson) { this.adviceJson = adviceJson; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
