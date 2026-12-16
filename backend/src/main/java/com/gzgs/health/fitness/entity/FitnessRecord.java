package com.gzgs.health.fitness.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("fitness_record")
public class FitnessRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long exerciseId;
    private String exerciseName;
    private Integer durationMinutes;
    private Integer intensityLevel;
    private BigDecimal caloriesBurned;
    private Integer rpe;
    private Integer muscleSoreness;
    private BigDecimal sleepHours;
    private String emotionTags;
    private LocalDate recordDate;
    private Integer isRecoveryDay;
    private String planSnapshot;
    private String remark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
