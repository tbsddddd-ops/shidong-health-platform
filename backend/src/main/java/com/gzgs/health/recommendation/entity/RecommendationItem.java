package com.gzgs.health.recommendation.entity;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class RecommendationItem {
    private Long foodId;
    private String foodName;
    private String category;
    private String mealType;
    private BigDecimal quantity;
    private BigDecimal calories;
    private BigDecimal protein;
    private BigDecimal fat;
    private BigDecimal carbs;
    private Double score;
    private String reason;
}
