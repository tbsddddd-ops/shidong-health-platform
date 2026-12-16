package com.gzgs.health.recommendation.rag;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.gzgs.health.diet.entity.FoodDictionary;
import com.gzgs.health.diet.mapper.FoodDictionaryMapper;
import com.gzgs.health.recommendation.entity.RecommendationItem;
import com.gzgs.health.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RagRecommendationServiceTest {
    private static final List<FoodDictionary> DISHES = Arrays.asList(
            dish(1L, "鸡胸肉", "蛋白质", 165, 31, 3.6, 0, 0),
            dish(2L, "三文鱼", "蛋白质", 208, 20.4, 13.4, 0, 0),
            dish(3L, "糙米饭", "主食", 116, 2.6, 0.9, 25.6, 1.8));

    @Mock private FoodDictionaryMapper foodMapper;
    private RagRecommendationService ragService;

    @BeforeEach
    void setUp() {
        when(foodMapper.selectList(any(Wrapper.class))).thenReturn(DISHES);
        ragService = new RagRecommendationService(foodMapper, new KnowledgeBaseLoader(),
                new LlmClient("", "", "", 1000));
    }

    @Test
    void shouldBuildIndexOverClausesAndDishes() {
        assertEquals(936, ragService.profileSize());
        assertEquals(DISHES.size() + new KnowledgeBaseLoader().load(null).size() + 936, ragService.indexSize());
        assertTrue(ragService.indexSize() >= 20, "索引应同时包含指南条款与菜品条目：" + ragService.indexSize());
    }

    @Test
    void shouldJudgeCandidateAgainstKnowledgeRanges() {
        assertEquals(1.0, ragService.judge(dish(1L, "鸡胸肉", "蛋白质", 165, 31, 3.6, 0, 0), "减脂").getPenalty(), 0.0001);
        // 脂肪供能比只在全天层面校验，高脂但能量密度不高的食材不再被菜品层判据降权
        assertEquals(1.0, ragService.judge(dish(2L, "三文鱼", "蛋白质", 208, 20.4, 13.4, 0, 0), "减脂").getPenalty(), 0.0001);
        // 减脂目标下高能量密度食材仍然降权
        assertTrue(ragService.judge(dish(4L, "核桃", "坚果", 646, 14.9, 58.8, 19.1, 9.5), "减脂").getPenalty() < 1.0);
    }

    @Test
    void shouldRetrieveKnowledgeByKeyword() {
        Map<String, Object> result = ragService.search("公筷分餐", 3);
        List<?> matches = (List<?>) result.get("matches");
        assertFalse(matches.isEmpty());
        Map<?, ?> first = (Map<?, ?>) matches.get(0);
        assertEquals("DG-2022-C8#1", first.get("id"));
        assertTrue(String.valueOf(first.get("source")).contains("中国居民膳食指南"));
    }

    @Test
    void shouldExplainWithTraceableClausesWithoutModelApi() {
        User user = new User();
        user.setId(7L);
        user.setFitnessGoal("减脂");
        user.setDietaryPreferences("[\"清淡\"]");
        user.setAllergies("[]");
        Map<String, List<RecommendationItem>> meals = new LinkedHashMap<String, List<RecommendationItem>>();
        meals.put("早餐", new ArrayList<RecommendationItem>(Arrays.asList(item(3L, "糙米饭", "主食", 150))));
        meals.put("午餐", new ArrayList<RecommendationItem>(Arrays.asList(item(1L, "鸡胸肉", "蛋白质", 120))));
        List<Map<String, Object>> adjustments = new ArrayList<Map<String, Object>>();
        adjustments.add(dishAdjustment());

        Map<String, Object> target = new LinkedHashMap<String, Object>();
        target.put("calories", BigDecimal.valueOf(1800));
        Map<String, Object> knowledge = ragService.explain(user, LocalDate.of(2026, 9, 20), target, meals,
                totals(), groups(), adjustments, false);

        assertEquals("协同过滤候选生成 + 知识库检索增强 + 营养规则校验", knowledge.get("pipeline"));
        assertEquals("本地模板（未配置大语言模型 API）", knowledge.get("explanationSource"));
        assertFalse(((List<?>) knowledge.get("retrieved")).isEmpty());
        assertEquals(1, ((List<?>) knowledge.get("candidateAdjustments")).size());
        assertFalse(((List<?>) knowledge.get("tips")).isEmpty());
        String explanation = String.valueOf(knowledge.get("explanation"));
        assertTrue(explanation.contains("依据【1】"), explanation);
        assertTrue(explanation.contains("高于推荐区间"), explanation);
        assertTrue(explanation.contains("三文鱼"), explanation);
    }

    private Map<String, Object> dishAdjustment() {
        Map<String, Object> record = new LinkedHashMap<String, Object>();
        record.put("foodName", "三文鱼");
        record.put("action", "降权");
        record.put("reason", "减脂目标下的能量密度判据 实测646.0kcal/100g，超出上限");
        return record;
    }

    private Map<String, BigDecimal> totals() {
        Map<String, BigDecimal> totals = new LinkedHashMap<String, BigDecimal>();
        totals.put("calories", BigDecimal.valueOf(1750));
        totals.put("protein", BigDecimal.valueOf(110));
        totals.put("fat", BigDecimal.valueOf(80));
        totals.put("carbs", BigDecimal.valueOf(160));
        return totals;
    }

    private Map<String, BigDecimal> groups() {
        Map<String, BigDecimal> groups = new LinkedHashMap<String, BigDecimal>();
        groups.put("谷类", BigDecimal.valueOf(150));
        groups.put("动物性食物", BigDecimal.valueOf(120));
        return groups;
    }

    private RecommendationItem item(Long foodId, String name, String category, double quantity) {
        RecommendationItem item = new RecommendationItem();
        item.setFoodId(foodId);
        item.setFoodName(name);
        item.setCategory(category);
        item.setQuantity(BigDecimal.valueOf(quantity));
        return item;
    }

    private static FoodDictionary dish(Long id, String name, String category, double calories, double protein,
                                       double fat, double carbs, double fiber) {
        FoodDictionary food = new FoodDictionary();
        food.setId(id);
        food.setName(name);
        food.setCategory(category);
        food.setCuisine("中式");
        food.setTaste("清淡");
        food.setUnit("100克");
        food.setSuitableGoals("[\"增肌\",\"减脂\",\"维持\"]");
        food.setCalories(BigDecimal.valueOf(calories));
        food.setProtein(BigDecimal.valueOf(protein));
        food.setFat(BigDecimal.valueOf(fat));
        food.setCarbs(BigDecimal.valueOf(carbs));
        food.setFiber(BigDecimal.valueOf(fiber));
        food.setStatus(1);
        food.setIsTemplate(0);
        return food;
    }
}
