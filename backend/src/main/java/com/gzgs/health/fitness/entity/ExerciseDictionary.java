package com.gzgs.health.fitness.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("exercise_dictionary")
public class ExerciseDictionary {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private String type;
    private Integer intensityLevel;
    private BigDecimal metValue;
    private String suitableGoals;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
