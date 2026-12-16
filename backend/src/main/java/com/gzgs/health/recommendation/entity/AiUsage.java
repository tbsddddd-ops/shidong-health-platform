package com.gzgs.health.recommendation.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("ai_usage")
public class AiUsage {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String requestId;
    private String requestType;
    private String model;
    private LocalDate usageDate;
    private Integer promptTokens;
    private Integer completionTokens;
    private BigDecimal estimatedCost;
    private LocalDateTime createdAt;
}
