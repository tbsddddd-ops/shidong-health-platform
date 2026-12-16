package com.gzgs.health.diet.entity;

import lombok.Data;

import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.time.LocalDate;

public final class DietRequests {
    private DietRequests() {
    }

    @Data
    public static class RecordRequest {
        @NotNull(message = "食物不能为空")
        private Long foodId;
        @NotNull(message = "食用量不能为空")
        @DecimalMin(value = "0.01", message = "食用量必须大于0")
        private BigDecimal quantity;
        @NotBlank(message = "餐次不能为空")
        @Pattern(regexp = "早餐|午餐|晚餐|加餐", message = "餐次必须为早餐、午餐、晚餐或加餐")
        private String mealType;
        private LocalDate recordDate;
        private String remark;
    }

    @Data
    public static class UpdateRequest {
        @DecimalMin(value = "0.01", message = "食用量必须大于0")
        private BigDecimal quantity;
        @Pattern(regexp = "早餐|午餐|晚餐|加餐", message = "餐次必须为早餐、午餐、晚餐或加餐")
        private String mealType;
        private LocalDate recordDate;
        private String remark;
    }

    /**
     * 拍照识图请求：只接受图片本身与落库位置，识别结果由服务端写回饮食记录。
     */
    @Data
    public static class VisionRequest {
        /** 图片的 base64 内容，不带 data URL 前缀 */
        private String image;
        /** 图片 MIME 类型，缺省按 image/jpeg 处理 */
        private String mediaType;
        /** 识别结果写入的餐次，缺省按当前时间推断 */
        private String mealType;
        /** 识别结果写入的日期，缺省为当天 */
        private LocalDate recordDate;
    }
}
