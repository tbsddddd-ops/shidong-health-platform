package com.gzgs.health.recommendation.mapper;

import com.gzgs.health.recommendation.entity.FoodInteraction;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface RecommendationMapper {
    @Select("SELECT user_id, food_id, SUM(quantity) AS score FROM diet_record GROUP BY user_id, food_id")
    List<FoodInteraction> selectInteractions();
}
