package com.example.thesis.dto;

import jakarta.validation.constraints.Size;

public record DefenseApplyRequest(
        @Size(max = 1000, message = "答辩申请说明不能超过 1000 字")
        String applicationNote
) {
}
