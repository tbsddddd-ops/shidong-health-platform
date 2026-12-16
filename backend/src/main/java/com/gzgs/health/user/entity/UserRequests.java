package com.gzgs.health.user.entity;

import lombok.Data;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.Email;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public final class UserRequests {
    private UserRequests() {
    }

    @Data
    public static class RegisterRequest {
        @NotBlank(message = "用户名不能为空")
        @Size(min = 3, max = 50, message = "用户名长度必须为3-50个字符")
        private String username;
        @NotBlank(message = "密码不能为空")
        @Size(min = 6, max = 50, message = "密码长度必须为6-50个字符")
        private String password;
        @Size(max = 50, message = "昵称不能超过50个字符")
        private String nickname;
    }

    @Data
    public static class LoginRequest {
        @NotBlank(message = "用户名不能为空")
        @Size(max = 50, message = "用户名不能超过50个字符")
        private String username;
        @NotBlank(message = "密码不能为空")
        @Size(max = 50, message = "密码不能超过50个字符")
        private String password;
    }

    @Data
    public static class ProfileRequest {
        @Size(max = 50, message = "昵称不能超过50个字符")
        private String nickname;
        @Pattern(regexp = "男|女|未设置", message = "性别取值不合法")
        private String gender;
        @Min(value = 0, message = "年龄不能小于0")
        @Max(value = 100, message = "年龄不能超过100")
        private Integer age;
        @javax.validation.constraints.DecimalMin(value = "0", message = "身高不能小于0")
        @javax.validation.constraints.DecimalMax(value = "250", message = "身高不能超过250厘米")
        private BigDecimal height;
        @javax.validation.constraints.DecimalMin(value = "0", message = "体重不能小于0")
        @javax.validation.constraints.DecimalMax(value = "300", message = "体重不能超过300千克")
        private BigDecimal weight;
        @javax.validation.constraints.DecimalMin(value = "0", message = "体脂率不能小于0")
        @javax.validation.constraints.DecimalMax(value = "80", message = "体脂率不能超过80%")
        private BigDecimal bodyFat;
        @Pattern(regexp = "久坐|轻度活动|中度活动|高度活动|极高活动", message = "活动水平取值不合法")
        private String activityLevel;
        @Pattern(regexp = "增肌|减脂|维持", message = "健身目标取值不合法")
        private String fitnessGoal;
        @Size(max = 8, message = "饮食偏好最多选择8项")
        private List<String> dietaryPreferences = new ArrayList<String>();
        @Size(max = 10, message = "忌口最多选择10项")
        private List<String> allergies = new ArrayList<String>();
    }

    @Data
    public static class PostRequest {
        @NotBlank(message = "动态内容不能为空")
        @Size(max = 1000, message = "动态内容不能超过1000字")
        private String content;
    }

    @Data
    public static class CommentRequest {
        @NotBlank(message = "评论内容不能为空")
        @Size(max = 500, message = "评论内容不能超过500字")
        private String content;
    }

    @Data
    public static class AuditRequest {
        @NotBlank(message = "审核状态不能为空")
        @Pattern(regexp = "APPROVED|REJECTED", message = "审核状态必须为APPROVED或REJECTED")
        private String status;
        @Size(max = 255, message = "审核备注不能超过255字")
        private String remark;
    }

    @Data
    public static class StatusRequest {
        @NotNull(message = "账号状态不能为空")
        @Min(value = 0, message = "账号状态只能为0或1")
        @Max(value = 1, message = "账号状态只能为0或1")
        private Integer status;
    }

    @Data
    public static class WechatLoginRequest {
        @NotBlank(message = "微信登录凭证不能为空")
        @Size(max = 128, message = "微信登录凭证不合法")
        private String code;
        @Size(max = 50, message = "昵称不能超过50个字符")
        private String nickname;
    }

    @Data
    public static class BindWechatRequest {
        @NotBlank(message = "微信登录凭证不能为空")
        @Size(max = 128, message = "微信登录凭证不合法")
        private String code;
    }

    @Data
    public static class EmailCodeRequest {
        @NotBlank(message = "邮箱不能为空")
        @Email(message = "邮箱格式不正确")
        @Size(max = 120, message = "邮箱不能超过120个字符")
        private String email;
        @NotBlank(message = "用途不能为空")
        @Pattern(regexp = "RESET_PASSWORD|BIND_EMAIL", message = "验证码用途不合法")
        private String purpose;
    }

    @Data
    public static class ResetPasswordRequest {
        @NotBlank(message = "邮箱不能为空")
        @Email(message = "邮箱格式不正确")
        private String email;
        @NotBlank(message = "验证码不能为空")
        @Pattern(regexp = "\\d{6}", message = "验证码必须为6位数字")
        private String code;
        @NotBlank(message = "新密码不能为空")
        @Size(min = 6, max = 50, message = "新密码长度必须为6-50个字符")
        private String newPassword;
    }

    @Data
    public static class BindEmailRequest {
        @NotBlank(message = "邮箱不能为空")
        @Email(message = "邮箱格式不正确")
        private String email;
        @NotBlank(message = "验证码不能为空")
        @Pattern(regexp = "\\d{6}", message = "验证码必须为6位数字")
        private String code;
    }

    @Data
    public static class ReportRequest {
        @NotBlank(message = "举报原因不能为空")
        @Size(max = 255, message = "举报原因不能超过255字")
        private String reason;
    }

    @Data
    public static class ReportHandleRequest {
        @NotBlank(message = "处理结果不能为空")
        @Pattern(regexp = "RESOLVED|REJECTED", message = "处理结果不合法")
        private String status;
    }
}
