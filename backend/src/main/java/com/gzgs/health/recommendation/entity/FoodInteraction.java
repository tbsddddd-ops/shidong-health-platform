package com.gzgs.health.recommendation.entity;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class FoodInteraction {
    private Long userId;
    private Long foodId;
    private BigDecimal score;
}
