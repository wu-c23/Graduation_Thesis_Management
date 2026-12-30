CREATE TABLE IF NOT EXISTS sys_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    real_name VARCHAR(50) NOT NULL,
    role VARCHAR(20) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    token_version INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_sys_user_username UNIQUE (username)
);

-- v2.0：账号启停与令牌版本（停用、重置密码后旧 JWT 立即失效）
ALTER TABLE sys_user ADD COLUMN IF NOT EXISTS enabled BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE sys_user ADD COLUMN IF NOT EXISTS token_version INT NOT NULL DEFAULT 0;

CREATE TABLE IF NOT EXISTS project (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(200) NOT NULL,
    student_id BIGINT NOT NULL,
    advisor_id BIGINT NOT NULL,
    major VARCHAR(100),
    research_direction VARCHAR(100),
    topic_source VARCHAR(50),
    keywords VARCHAR(200),
    description VARCHAR(1000),
    thesis_type VARCHAR(20),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_project_student FOREIGN KEY (student_id) REFERENCES sys_user (id),
    CONSTRAINT fk_project_advisor FOREIGN KEY (advisor_id) REFERENCES sys_user (id)
);

-- v2.0：一个学生只允许有一个当前课题
CREATE UNIQUE INDEX IF NOT EXISTS uk_project_student ON project (student_id);

-- v1.1：补充论文管理所需的课题信息
ALTER TABLE project ADD COLUMN IF NOT EXISTS major VARCHAR(100);
ALTER TABLE project ADD COLUMN IF NOT EXISTS research_direction VARCHAR(100);
ALTER TABLE project ADD COLUMN IF NOT EXISTS topic_source VARCHAR(50);
ALTER TABLE project ADD COLUMN IF NOT EXISTS keywords VARCHAR(200);
ALTER TABLE project ADD COLUMN IF NOT EXISTS description VARCHAR(1000);
ALTER TABLE project ADD COLUMN IF NOT EXISTS thesis_type VARCHAR(20);

CREATE TABLE IF NOT EXISTS artifact (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    type VARCHAR(30) NOT NULL,
    file_path VARCHAR(255),
    file_name VARCHAR(255),
    external_url VARCHAR(500),
    status VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED',
    score INT,
    feedback VARCHAR(1000),
    test_case_count INT,
    test_pass_rate INT,
    defect_count INT,
    submitted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at TIMESTAMP,
    CONSTRAINT fk_artifact_project FOREIGN KEY (project_id) REFERENCES project (id)
);

-- 兼容第 2 周已创建的文件库：补充材料原始文件名
ALTER TABLE artifact ADD COLUMN IF NOT EXISTS file_name VARCHAR(255);
-- 第 4 周：测试报告统计字段
ALTER TABLE artifact ADD COLUMN IF NOT EXISTS test_case_count INT;
ALTER TABLE artifact ADD COLUMN IF NOT EXISTS test_pass_rate INT;
ALTER TABLE artifact ADD COLUMN IF NOT EXISTS defect_count INT;

CREATE TABLE IF NOT EXISTS design_review (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    reviewer_id BIGINT NOT NULL,
    score INT NOT NULL,
    comment VARCHAR(1000),
    result VARCHAR(20) NOT NULL,
    round_no INT NOT NULL DEFAULT 1,
    reviewed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_design_review_project FOREIGN KEY (project_id) REFERENCES project (id),
    CONSTRAINT fk_design_review_reviewer FOREIGN KEY (reviewer_id) REFERENCES sys_user (id)
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_design_review_project_round
    ON design_review (project_id, round_no);

CREATE TABLE IF NOT EXISTS weekly_report (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    week_no INT NOT NULL,
    content TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED',
    comment VARCHAR(1000),
    submitted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at TIMESTAMP,
    CONSTRAINT fk_weekly_report_project FOREIGN KEY (project_id) REFERENCES project (id)
);

-- 同一课题每周只保留一条周报，退回后原地修改并重新提交
CREATE UNIQUE INDEX IF NOT EXISTS uk_weekly_report_project_week
    ON weekly_report (project_id, week_no);

CREATE TABLE IF NOT EXISTS repo_binding (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    repo_url VARCHAR(500) NOT NULL,
    commit_count INT NOT NULL DEFAULT 0,
    latest_commit_at TIMESTAMP,
    last_sync_at TIMESTAMP,
    sync_status VARCHAR(20) NOT NULL DEFAULT 'NOT_SYNCED',
    CONSTRAINT uk_repo_binding_project UNIQUE (project_id),
    CONSTRAINT fk_repo_binding_project FOREIGN KEY (project_id) REFERENCES project (id)
);

-- 论文稿件：按版本追加，保留导师审阅意见与查重率
CREATE TABLE IF NOT EXISTS thesis_draft (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    version_no INT NOT NULL,
    title VARCHAR(200) NOT NULL,
    file_path VARCHAR(255) NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    note VARCHAR(1000),
    similarity_rate INT,
    status VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED',
    advisor_comment VARCHAR(1000),
    score INT,
    final_flag BOOLEAN NOT NULL DEFAULT FALSE,
    submitted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at TIMESTAMP,
    CONSTRAINT fk_thesis_draft_project FOREIGN KEY (project_id) REFERENCES project (id)
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_thesis_draft_project_version
    ON thesis_draft (project_id, version_no);

-- 答辩申请：每名学生一条，记录资格审查、答辩安排与成绩
CREATE TABLE IF NOT EXISTS defense_application (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    thesis_draft_id BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED',
    application_note VARCHAR(1000),
    advisor_comment VARCHAR(1000),
    defense_date TIMESTAMP,
    location VARCHAR(100),
    committee VARCHAR(200),
    score INT,
    result VARCHAR(20),
    result_comment VARCHAR(1000),
    applied_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at TIMESTAMP,
    completed_at TIMESTAMP,
    CONSTRAINT uk_defense_project UNIQUE (project_id),
    CONSTRAINT fk_defense_project FOREIGN KEY (project_id) REFERENCES project (id),
    CONSTRAINT fk_defense_draft FOREIGN KEY (thesis_draft_id) REFERENCES thesis_draft (id)
);

-- v2.1：AI 论文改进助手的历史记录（仅学生本人可查，输入与结构化建议随课题保存）
CREATE TABLE IF NOT EXISTS ai_guidance_record (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    student_id BIGINT NOT NULL,
    mode VARCHAR(30) NOT NULL,
    review_comments TEXT,
    excerpt TEXT,
    goal VARCHAR(300),
    advice_json TEXT NOT NULL,
    provider VARCHAR(50) NOT NULL,
    model VARCHAR(120) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_ai_guidance_project FOREIGN KEY (project_id) REFERENCES project (id),
    CONSTRAINT fk_ai_guidance_student FOREIGN KEY (student_id) REFERENCES sys_user (id)
);

CREATE INDEX IF NOT EXISTS idx_ai_guidance_student_created
    ON ai_guidance_record (student_id, created_at);
