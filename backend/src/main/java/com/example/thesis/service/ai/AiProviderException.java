package com.example.thesis.service.ai;

/**
 * AI 提供方调用/输出解析失败。消息只包含安全的诊断信息，不包含密钥或论文原文。
 */
public class AiProviderException extends RuntimeException {
    public AiProviderException(String message) {
        super(message);
    }

    public AiProviderException(String message, Throwable cause) {
        super(message, cause);
    }
}
