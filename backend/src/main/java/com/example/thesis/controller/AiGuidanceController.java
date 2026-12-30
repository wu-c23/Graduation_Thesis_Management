package com.example.thesis.controller;

import com.example.thesis.auth.AuthContext;
import com.example.thesis.common.ApiResponse;
import com.example.thesis.dto.AiAdviceRequest;
import com.example.thesis.dto.AiAdviceView;
import com.example.thesis.dto.AiStatusView;
import com.example.thesis.service.AiGuidanceService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 学生专属 AI 论文助手。路径位于 /api/student/**，由 AuthInterceptor 限定仅 STUDENT 可访问。
 */
@RestController
@RequestMapping("/api/student/ai")
public class AiGuidanceController {

    private final AiGuidanceService aiGuidanceService;

    public AiGuidanceController(AiGuidanceService aiGuidanceService) {
        this.aiGuidanceService = aiGuidanceService;
    }

    @GetMapping("/status")
    public ApiResponse<AiStatusView> status() {
        return ApiResponse.ok(aiGuidanceService.status());
    }

    @PostMapping("/advice")
    public ApiResponse<AiAdviceView> advice(
            @Valid @RequestBody AiAdviceRequest request,
            HttpServletRequest httpRequest
    ) {
        return ApiResponse.ok(aiGuidanceService.advice(AuthContext.get(httpRequest).id(), request));
    }

    @GetMapping("/history")
    public ApiResponse<List<AiAdviceView>> history(
            @RequestParam(defaultValue = "8") int limit,
            HttpServletRequest httpRequest
    ) {
        return ApiResponse.ok(aiGuidanceService.history(AuthContext.get(httpRequest).id(), limit));
    }
}
