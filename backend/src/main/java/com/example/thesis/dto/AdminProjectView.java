package com.example.thesis.dto;

import java.time.LocalDateTime;

public record AdminProjectView(
        Long id,
        String title,
        UserView student,
        UserView advisor,
        String major,
        String researchDirection,
        String topicSource,
        String keywords,
        String description,
        String thesisType,
        LocalDateTime createdAt
) {
}
