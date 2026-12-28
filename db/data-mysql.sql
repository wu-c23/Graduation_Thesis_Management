-- MySQL 8.0 种子数据（密码均为 123456，BCrypt 存储）
USE thesis_platform;

INSERT INTO sys_user (id, username, password_hash, real_name, role) VALUES
(1, 'stu001', '$2b$10$TGJuZlTcc4.6SZP/6tevzepENGEd.fKQB4ePo8T0aykucgfpxUFdi', '张同学', 'STUDENT'),
(2, 'stu002', '$2b$10$TGJuZlTcc4.6SZP/6tevzepENGEd.fKQB4ePo8T0aykucgfpxUFdi', '李同学', 'STUDENT'),
(3, 'tea001', '$2b$10$TGJuZlTcc4.6SZP/6tevzepENGEd.fKQB4ePo8T0aykucgfpxUFdi', '王老师', 'ADVISOR'),
(100, 'admin', '$2b$10$TGJuZlTcc4.6SZP/6tevzepENGEd.fKQB4ePo8T0aykucgfpxUFdi', '系统管理员', 'ADMIN')
ON DUPLICATE KEY UPDATE
    username = VALUES(username),
    password_hash = VALUES(password_hash),
    real_name = VALUES(real_name),
    role = VALUES(role);

INSERT INTO project (id, title, student_id, advisor_id, major, research_direction, topic_source, keywords, description, thesis_type) VALUES
(1, '基于 Spring Boot 的图书管理系统', 1, 3, '软件工程', '软件工程与信息系统', '教师科研',
 'Spring Boot；图书管理；过程管理', '面向高校图书馆的借阅、库存与读者管理平台，重点验证需求分析、原型设计、测试与论文写作的完整过程。', '设计'),
(2, '校园二手交易平台', 2, 3, '计算机科学与技术', '电子商务与推荐系统', '学生自拟',
 '校园二手；Spring Boot；交易平台', '面向校园场景的二手物品发布、搜索与交易平台，研究信任机制与推荐策略在校园交易中的应用。', '设计')
ON DUPLICATE KEY UPDATE
    title = VALUES(title),
    student_id = VALUES(student_id),
    advisor_id = VALUES(advisor_id),
    major = VALUES(major),
    research_direction = VALUES(research_direction),
    topic_source = VALUES(topic_source),
    keywords = VALUES(keywords),
    description = VALUES(description),
    thesis_type = VALUES(thesis_type);
