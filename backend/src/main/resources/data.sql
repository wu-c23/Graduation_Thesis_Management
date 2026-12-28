MERGE INTO sys_user (id, username, password_hash, real_name, role) KEY (id) VALUES
(1, 'stu001', '$2b$10$TGJuZlTcc4.6SZP/6tevzepENGEd.fKQB4ePo8T0aykucgfpxUFdi', '张同学', 'STUDENT');

MERGE INTO sys_user (id, username, password_hash, real_name, role) KEY (id) VALUES
(2, 'stu002', '$2b$10$TGJuZlTcc4.6SZP/6tevzepENGEd.fKQB4ePo8T0aykucgfpxUFdi', '李同学', 'STUDENT');

MERGE INTO sys_user (id, username, password_hash, real_name, role) KEY (id) VALUES
(3, 'tea001', '$2b$10$TGJuZlTcc4.6SZP/6tevzepENGEd.fKQB4ePo8T0aykucgfpxUFdi', '王老师', 'ADVISOR');

-- 本地演示管理员（密码 123456，BCrypt 存储）；仅用于课程本地演示，不用于生产。
MERGE INTO sys_user (id, username, password_hash, real_name, role) KEY (id) VALUES
(100, 'admin', '$2b$10$TGJuZlTcc4.6SZP/6tevzepENGEd.fKQB4ePo8T0aykucgfpxUFdi', '系统管理员', 'ADMIN');

MERGE INTO project (id, title, student_id, advisor_id, major, research_direction, topic_source, keywords, description, thesis_type) KEY (id) VALUES
(1, '基于 Spring Boot 的图书管理系统', 1, 3, '软件工程', '软件工程与信息系统', '教师科研',
 'Spring Boot；图书管理；过程管理', '面向高校图书馆的借阅、库存与读者管理平台，重点验证需求分析、原型设计、测试与论文写作的完整过程。', '设计');

MERGE INTO project (id, title, student_id, advisor_id, major, research_direction, topic_source, keywords, description, thesis_type) KEY (id) VALUES
(2, '校园二手交易平台', 2, 3, '计算机科学与技术', '电子商务与推荐系统', '学生自拟',
 '校园二手；Spring Boot；交易平台', '面向校园场景的二手物品发布、搜索与交易平台，研究信任机制与推荐策略在校园交易中的应用。', '设计');
