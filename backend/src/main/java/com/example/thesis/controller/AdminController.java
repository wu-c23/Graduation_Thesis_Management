package com.example.thesis.controller;

import com.example.thesis.auth.AuthContext;
import com.example.thesis.common.ApiResponse;
import com.example.thesis.dto.AdminPasswordResetRequest;
import com.example.thesis.dto.AdminProjectRequest;
import com.example.thesis.dto.AdminProjectView;
import com.example.thesis.dto.AdminUserCreateRequest;
import com.example.thesis.dto.AdminUserStatusRequest;
import com.example.thesis.dto.AdminUserUpdateRequest;
import com.example.thesis.dto.AdminUserView;
import com.example.thesis.service.AdminService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理员接口，仅 ADMIN 可访问（拦截器在进入控制器前完成服务端角色校验）。
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/users")
    public ApiResponse<List<AdminUserView>> users() {
        return ApiResponse.ok(adminService.listUsers());
    }

    @PostMapping("/users")
    public ApiResponse<AdminUserView> createUser(@Valid @RequestBody AdminUserCreateRequest request) {
        return ApiResponse.ok(adminService.createUser(request));
    }

    @PutMapping("/users/{userId}")
    public ApiResponse<AdminUserView> updateUser(
            @PathVariable Long userId,
            @Valid @RequestBody AdminUserUpdateRequest request
    ) {
        return ApiResponse.ok(adminService.updateProfile(userId, request));
    }

    @PostMapping("/users/{userId}/status")
    public ApiResponse<AdminUserView> setUserStatus(
            @PathVariable Long userId,
            @Valid @RequestBody AdminUserStatusRequest request,
            HttpServletRequest servletRequest
    ) {
        return ApiResponse.ok(adminService.setEnabled(
                AuthContext.get(servletRequest).id(), userId, request.enabled()));
    }

    @PostMapping("/users/{userId}/reset-password")
    public ApiResponse<AdminUserView> resetPassword(
            @PathVariable Long userId,
            @Valid @RequestBody AdminPasswordResetRequest request
    ) {
        return ApiResponse.ok(adminService.resetPassword(userId, request.newPassword()));
    }

    @GetMapping("/projects")
    public ApiResponse<List<AdminProjectView>> projects() {
        return ApiResponse.ok(adminService.listProjects());
    }

    @PostMapping("/projects")
    public ApiResponse<AdminProjectView> createProject(@Valid @RequestBody AdminProjectRequest request) {
        return ApiResponse.ok(adminService.createProject(request));
    }

    @PutMapping("/projects/{projectId}")
    public ApiResponse<AdminProjectView> updateProject(
            @PathVariable Long projectId,
            @Valid @RequestBody AdminProjectRequest request
    ) {
        return ApiResponse.ok(adminService.updateProject(projectId, request));
    }
}
