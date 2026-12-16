package com.gzgs.health.diet.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("food_dictionary")
public class FoodDictionary {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private String category;
    private String cuisine;
    private String taste;
    private BigDecimal calories;
    private BigDecimal protein;
    private BigDecimal fat;
    private BigDecimal carbs;
    private BigDecimal fiber;
    private String unit;
    private String suitableGoals;
    private Integer isTemplate;
    private String templateItems;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
