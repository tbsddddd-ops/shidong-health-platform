package com.gzgs.health.fitness.entity;

import lombok.Data;

import javax.validation.Valid;
import javax.validation.constraints.DecimalMax;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class FitnessRequests {
    private FitnessRequests() {
    }

    @Data
    public static class PlanRequest {
        @Valid
        private List<PlanItem> items = new ArrayList<PlanItem>();
    }

    @Data
    public static class PlanItem {
        @NotNull(message = "运动项目不能为空")
        private Long exerciseId;
        private String exerciseName;
        @NotNull(message = "计划时长不能为空")
        @Min(value = 1, message = "计划时长必须在1-600分钟之间")
        @Max(value = 600, message = "计划时长必须在1-600分钟之间")
        private Integer durationMinutes;
        @Min(value = 1, message = "运动强度必须在1-5之间")
        @Max(value = 5, message = "运动强度必须在1-5之间")
        private Integer intensityLevel;
        @NotBlank(message = "星期不能为空")
        @Pattern(regexp = "星期一|星期二|星期三|星期四|星期五|星期六|星期日", message = "星期取值不合法")
        private String dayOfWeek;
    }

    @Data
    public static class RecordRequest {
        @NotNull(message = "运动项目不能为空")
        private Long exerciseId;
        @NotNull(message = "运动时长不能为空")
        @Min(value = 1, message = "运动时长必须在1-600分钟之间")
        @Max(value = 600, message = "运动时长必须在1-600分钟之间")
        private Integer durationMinutes;
        @NotNull(message = "运动强度不能为空")
        @Min(value = 1, message = "运动强度必须在1-5之间")
        @Max(value = 5, message = "运动强度必须在1-5之间")
        private Integer intensityLevel;
        @NotNull(message = "RPE不能为空")
        @Min(value = 1, message = "RPE必须在1-5之间")
        @Max(value = 5, message = "RPE必须在1-5之间")
        private Integer rpe;
        @NotNull(message = "肌肉酸痛不能为空")
        @Min(value = 1, message = "肌肉酸痛必须在1-5之间")
        @Max(value = 5, message = "肌肉酸痛必须在1-5之间")
        private Integer muscleSoreness;
        @NotNull(message = "睡眠时长不能为空")
        @DecimalMin(value = "0", message = "睡眠时长必须在0-24小时之间")
        @DecimalMax(value = "24", message = "睡眠时长必须在0-24小时之间")
        private BigDecimal sleepHours;
        private List<String> emotionTags = new ArrayList<String>();
        private LocalDate recordDate;
        private Boolean recoveryDay;
        private String remark;
    }

    @Data
    public static class UpdateRequest {
        @Min(value = 1, message = "运动时长必须在1-600分钟之间")
        @Max(value = 600, message = "运动时长必须在1-600分钟之间")
        private Integer durationMinutes;
        @Min(value = 1, message = "运动强度必须在1-5之间")
        @Max(value = 5, message = "运动强度必须在1-5之间")
        private Integer intensityLevel;
        @Min(value = 1, message = "RPE必须在1-5之间")
        @Max(value = 5, message = "RPE必须在1-5之间")
        private Integer rpe;
        @Min(value = 1, message = "肌肉酸痛必须在1-5之间")
        @Max(value = 5, message = "肌肉酸痛必须在1-5之间")
        private Integer muscleSoreness;
        @DecimalMin(value = "0", message = "睡眠时长必须在0-24小时之间")
        @DecimalMax(value = "24", message = "睡眠时长必须在0-24小时之间")
        private BigDecimal sleepHours;
        private List<String> emotionTags = new ArrayList<String>();
        private LocalDate recordDate;
        private Boolean recoveryDay;
        private String remark;
    }
}
