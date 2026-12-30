package com.example.thesis.dto;

/**
 * AI 助手模式说明。绝不返回 API Key、Base URL 或任何凭据。
 */
public record AiStatusView(
        boolean liveModel,
        String mode,
        String provider,
        String model,
        String notice,
        String reviewModeLabel,
        String polishModeLabel,
        int maxReviewChars,
        int maxExcerptChars
) {
}
