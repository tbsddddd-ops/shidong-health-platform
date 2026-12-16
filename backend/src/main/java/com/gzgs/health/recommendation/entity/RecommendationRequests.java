package com.gzgs.health.recommendation.entity;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.time.LocalDate;

/**
 * 推荐模块请求体。对话式推荐只接收一条用户消息与可选日期，
 * 档案字段由服务端从消息中抽取，不接受客户端直接提交结构化档案。
 */
public final class RecommendationRequests {
    private RecommendationRequests() {
    }

    @Data
    public static class ChatRequest {
        /** 用户这条消息的原文，例如“我身高175，体重78公斤，想减脂，忌口虾，口味清淡” */
        @NotBlank(message = "消息不能为空")
        @Size(max = 500, message = "消息不能超过500字")
        private String message;
        /** 目标日期，缺省为当天 */
        private LocalDate date;
        /** 是否把抽取到的档案写回个人档案，缺省为写入 */
        private Boolean applyProfile;
    }
}
