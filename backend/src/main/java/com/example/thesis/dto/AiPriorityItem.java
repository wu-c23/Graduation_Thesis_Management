package com.example.thesis.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * AI 改进建议中的一个优先事项：问题、修改建议与定位。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AiPriorityItem(
        String level,
        String issue,
        String suggestion,
        String location
) {
}
