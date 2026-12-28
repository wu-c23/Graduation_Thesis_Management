package com.example.thesis.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.thesis.common.ApiException;
import com.example.thesis.dto.AdminProjectRequest;
import com.example.thesis.dto.AdminProjectView;
import com.example.thesis.dto.AdminUserCreateRequest;
import com.example.thesis.dto.AdminUserUpdateRequest;
import com.example.thesis.dto.AdminUserView;
import com.example.thesis.dto.UserView;
import com.example.thesis.entity.Project;
import com.example.thesis.entity.User;
import com.example.thesis.mapper.ProjectMapper;
import com.example.thesis.mapper.UserMapper;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 管理员工作台：账号维护、启停、重置密码，以及课题创建/编辑/导师改派。
 * 所有响应使用不含密码哈希的视图对象；本服务不记录明文密码。
 */
@Service
public class AdminService {

    private static final Set<String> CREATABLE_ROLES = Set.of("STUDENT", "ADVISOR");

    private final UserMapper userMapper;
    private final ProjectMapper projectMapper;
    private final PasswordEncoder passwordEncoder;

    public AdminService(
            UserMapper userMapper,
            ProjectMapper projectMapper,
            PasswordEncoder passwordEncoder
    ) {
        this.userMapper = userMapper;
        this.projectMapper = projectMapper;
        this.passwordEncoder = passwordEncoder;
    }

    public List<AdminUserView> listUsers() {
        List<User> users = userMapper.selectList(new LambdaQueryWrapper<User>().orderByAsc(User::getId));
        List<Project> projects = projectMapper.selectList(
                new LambdaQueryWrapper<Project>().orderByAsc(Project::getId));
        return toUserViews(users, projects);
    }

    public List<AdminProjectView> listProjects() {
        List<Project> projects = projectMapper.selectList(
                new LambdaQueryWrapper<Project>().orderByAsc(Project::getId));
        Map<Long, User> users = userMapper.selectList(null).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        return projects.stream().map(project -> toProjectView(project, users)).toList();
    }

    @Transactional
    public AdminUserView createUser(AdminUserCreateRequest request) {
        String username = request.username().trim();
        String realName = request.realName().trim();
        String role = normalizeCreatableRole(request.role());
        if (username.isEmpty() || realName.isEmpty()) {
            throw ApiException.badRequest("用户名和姓名不能为空");
        }
        if (request.password() == null || request.password().length() < 6
                || request.password().length() > 100) {
            throw ApiException.badRequest("密码长度需为 6–100 位");
        }
        Long existing = userMapper.selectCount(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, username));
        if (existing != null && existing > 0) {
            throw ApiException.badRequest("用户名已存在");
        }

        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRealName(realName);
        user.setRole(role);
        user.setEnabled(true);
        user.setTokenVersion(0);
        user.setCreatedAt(LocalDateTime.now());
        try {
            userMapper.insert(user);
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.badRequest("用户名已存在");
        }
        return toUserViews(List.of(user), projectMapper.selectList(null)).get(0);
    }

    @Transactional
    public AdminUserView updateProfile(Long userId, AdminUserUpdateRequest request) {
        User user = requireUser(userId);
        String realName = request.realName().trim();
        if (realName.isEmpty()) {
            throw ApiException.badRequest("姓名不能为空");
        }
        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, userId)
                .set(User::getRealName, realName));
        user.setRealName(realName);
        return toUserViews(List.of(user), projectMapper.selectList(null)).get(0);
    }

    /**
     * 启停账号同时递增 token_version；停用后旧 Token 在下一次请求即被拦截，
     * 重新启用也不会让停用前签发的 Token 复活。
     */
    @Transactional
    public AdminUserView setEnabled(Long actorId, Long userId, boolean enabled) {
        User user = requireUser(userId);
        if (!enabled && Objects.equals(actorId, userId)) {
            throw ApiException.badRequest("不能停用当前登录的管理员账号");
        }
        if (!enabled && "ADMIN".equals(user.getRole())) {
            throw ApiException.badRequest("管理员账号不可停用");
        }
        if (!Boolean.valueOf(enabled).equals(user.getEnabled())) {
            int nextVersion = (user.getTokenVersion() == null ? 0 : user.getTokenVersion()) + 1;
            userMapper.update(null, new LambdaUpdateWrapper<User>()
                    .eq(User::getId, userId)
                    .set(User::getEnabled, enabled)
                    .set(User::getTokenVersion, nextVersion));
            user.setEnabled(enabled);
            user.setTokenVersion(nextVersion);
        }
        return toUserViews(List.of(user), projectMapper.selectList(null)).get(0);
    }

    /**
     * 重置密码使用 BCrypt，不回显明文/哈希，并递增令牌版本使旧会话全部失效。
     */
    @Transactional
    public AdminUserView resetPassword(Long userId, String newPassword) {
        User user = requireUser(userId);
        if (newPassword == null || newPassword.length() < 6 || newPassword.length() > 100) {
            throw ApiException.badRequest("密码长度需为 6–100 位");
        }
        int nextVersion = (user.getTokenVersion() == null ? 0 : user.getTokenVersion()) + 1;
        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, userId)
                .set(User::getPasswordHash, passwordEncoder.encode(newPassword))
                .set(User::getTokenVersion, nextVersion));
        user.setTokenVersion(nextVersion);
        return toUserViews(List.of(user), projectMapper.selectList(null)).get(0);
    }

    @Transactional
    public AdminProjectView createProject(AdminProjectRequest request) {
        User student = requireAssignableUser(request.studentId(), "STUDENT", "学生");
        User advisor = requireAssignableUser(request.advisorId(), "ADVISOR", "导师");
        Long existing = projectMapper.selectCount(new LambdaQueryWrapper<Project>()
                .eq(Project::getStudentId, student.getId()));
        if (existing != null && existing > 0) {
            throw ApiException.badRequest("该学生已有课题，一个学生只能有一个当前课题");
        }

        Project project = new Project();
        applyProjectFields(project, request, student.getId(), advisor.getId());
        project.setCreatedAt(LocalDateTime.now());
        try {
            projectMapper.insert(project);
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.badRequest("该学生已有课题，一个学生只能有一个当前课题");
        }
        return toProjectView(project, Map.of(student.getId(), student, advisor.getId(), advisor));
    }

    @Transactional
    public AdminProjectView updateProject(Long projectId, AdminProjectRequest request) {
        Project project = projectMapper.selectById(projectId);
        if (project == null) {
            throw ApiException.notFound("课题不存在");
        }
        User student = requireAssignableUser(request.studentId(), "STUDENT", "学生");
        User advisor = requireAssignableUser(request.advisorId(), "ADVISOR", "导师");
        Long duplicate = projectMapper.selectCount(new LambdaQueryWrapper<Project>()
                .eq(Project::getStudentId, student.getId())
                .ne(Project::getId, projectId));
        if (duplicate != null && duplicate > 0) {
            throw ApiException.badRequest("该学生已有课题，一个学生只能有一个当前课题");
        }
        applyProjectFields(project, request, student.getId(), advisor.getId());
        try {
            projectMapper.update(null, new LambdaUpdateWrapper<Project>()
                    .eq(Project::getId, projectId)
                    .set(Project::getTitle, project.getTitle())
                    .set(Project::getStudentId, project.getStudentId())
                    .set(Project::getAdvisorId, project.getAdvisorId())
                    .set(Project::getMajor, project.getMajor())
                    .set(Project::getResearchDirection, project.getResearchDirection())
                    .set(Project::getTopicSource, project.getTopicSource())
                    .set(Project::getKeywords, project.getKeywords())
                    .set(Project::getDescription, project.getDescription())
                    .set(Project::getThesisType, project.getThesisType()));
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.badRequest("该学生已有课题，一个学生只能有一个当前课题");
        }
        return toProjectView(project, Map.of(student.getId(), student, advisor.getId(), advisor));
    }

    private List<AdminUserView> toUserViews(List<User> users, List<Project> projects) {
        Map<Long, User> usersById = users.stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        Map<Long, Project> projectByStudent = projects.stream()
                .collect(Collectors.toMap(Project::getStudentId, Function.identity(), (left, right) -> left));
        Map<Long, Long> studentCountByAdvisor = projects.stream()
                .collect(Collectors.groupingBy(Project::getAdvisorId, Collectors.counting()));
        Map<Long, User> allUsers = userMapper.selectList(null).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        Map<Long, User> lookup = new LinkedHashMap<>(allUsers);
        lookup.putAll(usersById);

        return users.stream().map(user -> {
            Project project = projectByStudent.get(user.getId());
            User advisor = project == null ? null : lookup.get(project.getAdvisorId());
            return new AdminUserView(
                    user.getId(),
                    user.getUsername(),
                    user.getRealName(),
                    user.getRole(),
                    Boolean.TRUE.equals(user.getEnabled()),
                    user.getCreatedAt(),
                    project == null ? null : project.getId(),
                    project == null ? null : project.getTitle(),
                    advisor == null ? null : advisor.getId(),
                    advisor == null ? null : advisor.getRealName(),
                    "ADVISOR".equals(user.getRole())
                            ? studentCountByAdvisor.getOrDefault(user.getId(), 0L) : null
            );
        }).toList();
    }

    private AdminProjectView toProjectView(Project project, Map<Long, User> users) {
        User student = users.get(project.getStudentId());
        User advisor = users.get(project.getAdvisorId());
        return new AdminProjectView(
                project.getId(),
                project.getTitle(),
                student == null ? null : UserView.from(student),
                advisor == null ? null : UserView.from(advisor),
                project.getMajor(),
                project.getResearchDirection(),
                project.getTopicSource(),
                project.getKeywords(),
                project.getDescription(),
                project.getThesisType(),
                project.getCreatedAt()
        );
    }

    private User requireAssignableUser(Long userId, String role, String label) {
        User user = userId == null ? null : userMapper.selectById(userId);
        if (user == null) {
            throw ApiException.badRequest(label + "账号不存在");
        }
        if (!role.equals(user.getRole())) {
            throw ApiException.badRequest("所选用户不是" + label + "账号");
        }
        if (!Boolean.TRUE.equals(user.getEnabled())) {
            throw ApiException.badRequest("所选" + label + "账号已停用，请先启用");
        }
        return user;
    }

    private User requireUser(Long userId) {
        User user = userId == null ? null : userMapper.selectById(userId);
        if (user == null) {
            throw ApiException.notFound("账号不存在");
        }
        return user;
    }

    private String normalizeCreatableRole(String rawRole) {
        String role = rawRole == null ? "" : rawRole.trim().toUpperCase(Locale.ROOT);
        if (!CREATABLE_ROLES.contains(role)) {
            throw ApiException.badRequest("只能创建学生或导师账号");
        }
        return role;
    }

    private void applyProjectFields(Project project, AdminProjectRequest request, Long studentId, Long advisorId) {
        String title = request.title().trim();
        if (title.isEmpty()) {
            throw ApiException.badRequest("课题名称不能为空");
        }
        project.setTitle(title);
        project.setStudentId(studentId);
        project.setAdvisorId(advisorId);
        project.setMajor(trimToNull(request.major()));
        project.setResearchDirection(trimToNull(request.researchDirection()));
        project.setTopicSource(trimToNull(request.topicSource()));
        project.setKeywords(trimToNull(request.keywords()));
        project.setDescription(trimToNull(request.description()));
        project.setThesisType(trimToNull(request.thesisType()));
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
