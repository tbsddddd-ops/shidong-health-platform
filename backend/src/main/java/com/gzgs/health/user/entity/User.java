package com.gzgs.health.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("sys_user")
public class User {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String username;
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password;
    private String email;
    @JsonIgnore
    private String wechatOpenid;
    @JsonIgnore
    private String wechatUnionid;
    @JsonIgnore
    private Integer tokenVersion;
    private String nickname;
    private String gender;
    private Integer age;
    private BigDecimal height;
    private BigDecimal weight;
    private BigDecimal bodyFat;
    private String activityLevel;
    private String fitnessGoal;
    private String dietaryPreferences;
    private String allergies;
    private String fitnessPlan;
    private String bodyMetricHistory;
    private String role;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public boolean isWechatBound() {
        return wechatOpenid != null && !wechatOpenid.trim().isEmpty();
    }
}
