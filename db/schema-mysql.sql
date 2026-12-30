-- MySQL 8.0 建表脚本（部署到 MySQL 时执行）
-- 开发阶段默认使用 H2，详见 README。

CREATE DATABASE IF NOT EXISTS thesis_platform
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_unicode_ci;

USE thesis_platform;

CREATE TABLE IF NOT EXISTS sys_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    real_name VARCHAR(50) NOT NULL,
    role VARCHAR(20) NOT NULL,
    enabled TINYINT(1) NOT NULL DEFAULT 1,
    token_version INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_sys_user_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS project (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(200) NOT NULL,
    student_id BIGINT NOT NULL,
    advisor_id BIGINT NOT NULL,
    major VARCHAR(100) NULL,
    research_direction VARCHAR(100) NULL,
    topic_source VARCHAR(50) NULL,
    keywords VARCHAR(200) NULL,
    description VARCHAR(1000) NULL,
    thesis_type VARCHAR(20) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_project_student (student_id),
    CONSTRAINT fk_project_student FOREIGN KEY (student_id) REFERENCES sys_user (id),
    CONSTRAINT fk_project_advisor FOREIGN KEY (advisor_id) REFERENCES sys_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS artifact (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    type VARCHAR(30) NOT NULL,
    file_path VARCHAR(255) NULL,
    file_name VARCHAR(255) NULL,
    external_url VARCHAR(500) NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED',
    score INT NULL,
    feedback VARCHAR(1000) NULL,
    test_case_count INT NULL,
    test_pass_rate INT NULL,
    defect_count INT NULL,
    submitted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at TIMESTAMP NULL,
    CONSTRAINT fk_artifact_project FOREIGN KEY (project_id) REFERENCES project (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS design_review (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    reviewer_id BIGINT NOT NULL,
    score INT NOT NULL,
    comment VARCHAR(1000) NULL,
    result VARCHAR(20) NOT NULL,
    round_no INT NOT NULL DEFAULT 1,
    reviewed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_design_review_project_round (project_id, round_no),
    CONSTRAINT fk_design_review_project FOREIGN KEY (project_id) REFERENCES project (id),
    CONSTRAINT fk_design_review_reviewer FOREIGN KEY (reviewer_id) REFERENCES sys_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS weekly_report (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    week_no INT NOT NULL,
    content TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED',
    comment VARCHAR(1000) NULL,
    submitted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at TIMESTAMP NULL,
    UNIQUE KEY uk_weekly_report_project_week (project_id, week_no),
    CONSTRAINT fk_weekly_report_project FOREIGN KEY (project_id) REFERENCES project (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS repo_binding (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    repo_url VARCHAR(500) NOT NULL,
    commit_count INT NOT NULL DEFAULT 0,
    latest_commit_at TIMESTAMP NULL,
    last_sync_at TIMESTAMP NULL,
    sync_status VARCHAR(20) NOT NULL DEFAULT 'NOT_SYNCED',
    UNIQUE KEY uk_repo_binding_project (project_id),
    CONSTRAINT fk_repo_binding_project FOREIGN KEY (project_id) REFERENCES project (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS thesis_draft (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    version_no INT NOT NULL,
    title VARCHAR(200) NOT NULL,
    file_path VARCHAR(255) NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    note VARCHAR(1000) NULL,
    similarity_rate INT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED',
    advisor_comment VARCHAR(1000) NULL,
    score INT NULL,
    final_flag TINYINT(1) NOT NULL DEFAULT 0,
    submitted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at TIMESTAMP NULL,
    UNIQUE KEY uk_thesis_draft_project_version (project_id, version_no),
    CONSTRAINT fk_thesis_draft_project FOREIGN KEY (project_id) REFERENCES project (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS defense_application (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    thesis_draft_id BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED',
    application_note VARCHAR(1000) NULL,
    advisor_comment VARCHAR(1000) NULL,
    defense_date TIMESTAMP NULL,
    location VARCHAR(100) NULL,
    committee VARCHAR(200) NULL,
    score INT NULL,
    result VARCHAR(20) NULL,
    result_comment VARCHAR(1000) NULL,
    applied_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at TIMESTAMP NULL,
    completed_at TIMESTAMP NULL,
    UNIQUE KEY uk_defense_project (project_id),
    CONSTRAINT fk_defense_project FOREIGN KEY (project_id) REFERENCES project (id),
    CONSTRAINT fk_defense_draft FOREIGN KEY (thesis_draft_id) REFERENCES thesis_draft (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- v2.1：AI 论文改进助手历史记录
CREATE TABLE IF NOT EXISTS ai_guidance_record (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    student_id BIGINT NOT NULL,
    mode VARCHAR(30) NOT NULL,
    review_comments TEXT NULL,
    excerpt TEXT NULL,
    goal VARCHAR(300) NULL,
    advice_json LONGTEXT NOT NULL,
    provider VARCHAR(50) NOT NULL,
    model VARCHAR(120) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_ai_guidance_student_created (student_id, created_at),
    CONSTRAINT fk_ai_guidance_project FOREIGN KEY (project_id) REFERENCES project (id),
    CONSTRAINT fk_ai_guidance_student FOREIGN KEY (student_id) REFERENCES sys_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
