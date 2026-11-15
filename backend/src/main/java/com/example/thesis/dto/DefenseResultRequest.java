package com.example.thesis.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * 导师录入答辩安排与结果。
 */
public record DefenseResultRequest(
        @NotNull(message = "答辩时间不能为空")
        LocalDateTime defenseDate,

        @NotBlank(message = "答辩地点不能为空")
        @Size(max = 100, message = "答辩地点不能超过 100 字")
        String location,

        @NotBlank(message = "答辩委员会不能为空")
        @Size(max = 200, message = "答辩委员会不能超过 200 字")
        String committee,

        @NotNull(message = "答辩成绩不能为空")
        @Min(value = 0, message = "答辩成绩不能小于 0")
        @Max(value = 100, message = "答辩成绩不能大于 100")
        Integer score,

        @NotBlank(message = "答辩结果不能为空")
        String result,

        @Size(max = 1000, message = "答辩评语不能超过 1000 字")
        String comment
) {
}
