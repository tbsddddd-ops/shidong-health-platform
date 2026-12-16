package com.gzgs.health.recommendation.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.gzgs.health.diet.entity.FoodDictionary;
import com.gzgs.health.diet.mapper.DietRecordMapper;
import com.gzgs.health.diet.mapper.FoodDictionaryMapper;
import com.gzgs.health.diet.service.DietService;
import com.gzgs.health.fitness.mapper.FitnessRecordMapper;
import com.gzgs.health.recommendation.entity.FoodInteraction;
import com.gzgs.health.recommendation.entity.RecommendationItem;
import com.gzgs.health.recommendation.mapper.RecommendationMapper;
import com.gzgs.health.recommendation.rag.KnowledgeBaseLoader;
import com.gzgs.health.recommendation.rag.LlmClient;
import com.gzgs.health.recommendation.rag.RagRecommendationService;
import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.mapper.UserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecommendationComparisonTest {
    @Mock private RecommendationMapper recommendationMapper;
    @Mock private FoodDictionaryMapper foodMapper;
    @Mock private DietRecordMapper dietRecordMapper;
    @Mock private FitnessRecordMapper fitnessRecordMapper;
    @Mock private UserMapper userMapper;
    @Mock private DietService dietService;

    @Test
    void shouldSwitchFromRuleOnlyColdStartToCollaborativeNutritionRecommendation() {
        RecommendationService service = new RecommendationService(recommendationMapper, foodMapper, dietRecordMapper,
                fitnessRecordMapper, userMapper, dietService,
                new RagRecommendationService(foodMapper, new KnowledgeBaseLoader(), new LlmClient("", "", "", 1000)));
        User user = new User();
        user.setId(7L); user.setFitnessGoal("维持"); user.setDietaryPreferences("[\"清淡\"]"); user.setAllergies("[]"); user.setBodyMetricHistory("[]");
        when(userMapper.selectById(7L)).thenReturn(user);
        when(dietService.calculateTarget(7L, LocalDate.of(2026, 9, 14))).thenReturn(target());
        List<FoodDictionary> foods = Arrays.asList(
                food(1L, "糙米饭", "主食"), food(2L, "燕麦粥", "主食"), food(3L, "全麦面包", "主食"),
                food(4L, "低脂牛奶", "乳制品"), food(5L, "苹果", "水果"), food(6L, "香蕉", "水果"),
                food(7L, "鸡胸肉", "蛋白质"), food(8L, "豆腐", "蛋白质"), food(9L, "西兰花", "蔬菜"), food(10L, "菠菜", "蔬菜"));
        when(foodMapper.selectList(any(Wrapper.class))).thenReturn(foods);
        when(foodMapper.selectById(anyLong())).thenAnswer(invocation -> foods.stream()
                .filter(item -> item.getId().equals(invocation.getArgument(0))).findFirst().orElse(null));

        List<FoodInteraction> interactions = new ArrayList<FoodInteraction>();
        interactions.add(interaction(7L, 1L, 100)); interactions.add(interaction(7L, 2L, 50));
        interactions.add(interaction(8L, 1L, 100)); interactions.add(interaction(8L, 2L, 50));
        interactions.add(interaction(8L, 3L, 100));
        when(recommendationMapper.selectInteractions()).thenReturn(new ArrayList<FoodInteraction>());
        Map<String, Object> ruleOnly = service.dailyPlan(7L, LocalDate.of(2026, 9, 14));
        when(recommendationMapper.selectInteractions()).thenReturn(interactions);
        Map<String, Object> hybrid = service.dailyPlan(7L, LocalDate.of(2026, 9, 14));
        assertTrue((Boolean) ruleOnly.get("coldStart"));
        assertTrue(String.valueOf(ruleOnly.get("method")).contains("偏好与营养规则"));
        assertFalse((Boolean) hybrid.get("coldStart"));
        assertTrue(String.valueOf(hybrid.get("method")).contains("协同过滤"));
        Map<String, List<RecommendationItem>> meals = (Map<String, List<RecommendationItem>>) hybrid.get("meals");        boolean hasCollaborativeReason = meals.values().stream().flatMap(List::stream)
                .anyMatch(item -> item.getReason() != null && item.getReason().contains("相似饮食历史"));
        assertTrue(hasCollaborativeReason);
        long ruleCollaborativeHits = countCollaborativeHits((Map<String, List<RecommendationItem>>) ruleOnly.get("meals"));
        long hybridCollaborativeHits = countCollaborativeHits(meals);
        assertEquals(0L, ruleCollaborativeHits);
        assertEquals(3L, hybridCollaborativeHits);
        assertEquals(5, passedRuleChecks(ruleOnly));
        assertEquals(5, passedRuleChecks(hybrid));
    }

    private long countCollaborativeHits(Map<String, List<RecommendationItem>> meals) {
        return meals.values().stream().flatMap(List::stream)
                .filter(item -> item.getReason() != null && item.getReason().contains("相似饮食历史"))
                .map(RecommendationItem::getFoodId).distinct().count();
    }

    private int passedRuleChecks(Map<String, Object> plan) {
        Object value = plan.get("ruleChecks");
        if (!(value instanceof Map)) return 0;
        int passed = 0;
        for (Object flag : ((Map<?, ?>) value).values()) {
            if (Boolean.TRUE.equals(flag)) passed++;
        }
        return passed;
    }

    private FoodInteraction interaction(Long userId, Long foodId, double score) {
        FoodInteraction interaction = new FoodInteraction();
        interaction.setUserId(userId); interaction.setFoodId(foodId); interaction.setScore(BigDecimal.valueOf(score));
        return interaction;
    }

    private FoodDictionary food(Long id, String name, String category) {
        FoodDictionary food = new FoodDictionary();
        food.setId(id); food.setName(name); food.setCategory(category); food.setCuisine("中式"); food.setTaste("清淡");
        food.setCalories(BigDecimal.valueOf(100)); food.setProtein(BigDecimal.valueOf(8));
        food.setFat(BigDecimal.valueOf(2)); food.setCarbs(BigDecimal.valueOf(12));
        food.setSuitableGoals("[\"维持\"]"); food.setStatus(1); food.setIsTemplate(0);
        return food;
    }

    private Map<String, Object> target() {
        Map<String, Object> target = new HashMap<String, Object>();
        target.put("calories", BigDecimal.valueOf(1800)); target.put("protein", BigDecimal.valueOf(112.5));
        target.put("fat", BigDecimal.valueOf(50)); target.put("carbs", BigDecimal.valueOf(225));
        return target;
    }
}
