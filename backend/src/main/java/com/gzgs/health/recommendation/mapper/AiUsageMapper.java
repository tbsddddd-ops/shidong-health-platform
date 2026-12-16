package com.gzgs.health.recommendation.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gzgs.health.recommendation.entity.AiUsage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDate;

@Mapper
public interface AiUsageMapper extends BaseMapper<AiUsage> {
    @Select("SELECT COUNT(*) FROM ai_usage WHERE user_id = #{userId} AND usage_date = #{date}")
    long countUserDay(@Param("userId") Long userId, @Param("date") LocalDate date);

    @Select("SELECT COALESCE(SUM(estimated_cost), 0) FROM ai_usage WHERE usage_date >= #{start} AND usage_date < #{end}")
    BigDecimal sumCost(@Param("start") LocalDate start, @Param("end") LocalDate end);

    @Insert("INSERT IGNORE INTO ai_budget_month(month_key) VALUES(#{month})")
    int ensureBudget(@Param("month") String month);

    @Update("UPDATE ai_budget_month SET reserved = reserved + #{reserve} WHERE month_key = #{month} "
            + "AND spent + reserved + #{reserve} <= #{limit}")
    int reserveBudget(@Param("month") String month, @Param("reserve") BigDecimal reserve,
                      @Param("limit") BigDecimal limit);

    @Update("UPDATE ai_budget_month SET reserved = GREATEST(reserved - #{reserved}, 0), "
            + "spent = spent + #{spent} WHERE month_key = #{month}")
    int settleBudget(@Param("month") String month, @Param("reserved") BigDecimal reserved,
                     @Param("spent") BigDecimal spent);
}
