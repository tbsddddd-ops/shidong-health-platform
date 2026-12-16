package com.gzgs.health.recommendation.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.gzgs.health.recommendation.rag.PlannedDish;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 菜品级推荐链路：以复合菜品（含每种食材克数）作为最终输出，脂肪供能比只在全天层面校验。
 */
@ExtendWith(MockitoExtension.class)
class RecommendationDishPlanTest {
    private static final LocalDate DATE = LocalDate.of(2026, 9, 22);

    @Mock private RecommendationMapper recommendationMapper;
    @Mock private FoodDictionaryMapper foodMapper;
    @Mock private DietRecordMapper dietRecordMapper;
    @Mock private FitnessRecordMapper fitnessRecordMapper;
    @Mock private UserMapper userMapper;
    @Mock private DietService dietService;

    @Test
    void shouldBuildDishLevelPlanWithIngredientGrams() throws Exception {
        Map<String, Object> plan = plan(baseFoods());
        Map<String, List<PlannedDish>> dishes = dishesOf(plan);

        assertEquals("RULE_FALLBACK", plan.get("selectionSource"));
        assertEquals("RULE_FALLBACK", knowledgeOf(plan).get("selectionSource"));

        assertEquals(Arrays.asList("早餐", "午餐", "晚餐", "加餐"), new ArrayList<String>(dishes.keySet()));
        assertTrue(dishes.get("早餐").size() >= 2, "早餐应有主食与荤菜：" + dishNames(dishes));
        assertTrue(dishes.get("午餐").size() >= 1, "午餐应至少有一道菜：" + dishNames(dishes));
        assertTrue(dishes.get("加餐").size() >= 1, "加餐应至少有一道菜：" + dishNames(dishes));

        List<String> names = dishNames(dishes);
        assertTrue(names.contains("西红柿炒蛋"), "应输出西红柿炒蛋这类复合菜品，而不是单品食材：" + names);
        assertEquals(names.size(), new LinkedHashSet<String>(names).size(), "同一道菜全天不应重复：" + names);

        for (List<PlannedDish> meal : dishes.values()) {
            for (PlannedDish dish : meal) {
                assertTrue(dish.getCalories().doubleValue() > 0, dish.getDishName() + " 应有营养合计");
                assertFalse(dish.getIngredients().isEmpty(), dish.getDishName() + " 应给出每种食材的克数");
                for (PlannedDish.Ingredient ingredient : dish.getIngredients()) {
                    assertTrue(ingredient.getGrams().doubleValue() > 0,
                            dish.getDishName() + " 的 " + ingredient.getFoodName() + " 克数应大于 0");
                }
            }
        }
        assertEquals("主食", dishes.get("早餐").get(0).getDishType());
        assertEquals("荤菜", dishes.get("早餐").get(1).getDishType());
        for (PlannedDish dish : dishes.get("加餐")) {
            assertEquals("加餐", dish.getDishType());
        }
        // 菜品级方案可用时不再回填食材级 meals
        for (List<RecommendationItem> items : mealsOf(plan).values()) {
            assertTrue(items.isEmpty(), "菜品级方案可用时 meals 应为空");
        }
        // 全天烹调油被钳制在膳食指南区间（25~30g）内
        Map<?, ?> oil = (Map<?, ?>) foodGroupOf(plan).get("烹调油");
        assertNotNull(oil, "foodGroup 应包含烹调油");
        assertEquals(true, oil.get("within"), "全天烹调油应落在 25~30g：" + oil.get("value"));

        String json = new ObjectMapper().writeValueAsString(plan.get("dishes"));
        assertTrue(json.contains("\"foodName\""), "菜品应给出食材名：" + json);
        assertTrue(json.contains("\"grams\""), "菜品应给出食材克数：" + json);
        assertFalse(json.contains("fatRatio"), "脂肪供能比只做全天校验，菜品对象不应带该字段：" + json);
        assertFalse(json.contains("\"recipe\""), "菜品对象不应嵌套整份菜谱：" + json);
    }

    @Test
    void shouldReplaceFattiestMeatDishWhenWholeDayFatRatioExceedsLimit() {
        List<FoodDictionary> foods = new ArrayList<FoodDictionary>(baseFoods());
        foods.addAll(Arrays.asList(
                food(15L, "豆腐", "豆制品", "清淡", 84, 6.6, 5.3, 3.4, 0),
                food(16L, "猪肉（瘦）", "蛋白质", "清淡", 143, 20.3, 6.2, 1.5, 0),
                food(17L, "鸡胸脯肉", "蛋白质", "清淡", 118, 24.6, 1.9, 0.6, 0)));
        Map<String, Object> plan = plan(foods);

        List<Map<String, Object>> adjustments = adjustmentsOf(plan);
        Map<String, Object> replacement = null;
        for (Map<String, Object> record : adjustments) {
            if ("替换".equals(record.get("action"))) {
                replacement = record;
                break;
            }
        }
        assertNotNull(replacement, "全天脂肪供能比超限时应触发同类低脂替换：" + adjustments);
        assertTrue(String.valueOf(replacement.get("reason")).contains("脂肪供能比"), String.valueOf(replacement.get("reason")));
        List<String> names = dishNames(dishesOf(plan));
        assertTrue(names.contains(String.valueOf(replacement.get("replacedBy"))),
                "替换后的菜品应出现在方案中：" + names);
        assertFalse(names.contains(String.valueOf(replacement.get("foodName"))),
                "被替换的菜品不应保留在方案中：" + names);

        // 菜品层只保留能量密度与纤维密度判据，脂肪供能比只在全天层面校验
        for (Map<String, Object> record : adjustments) {
            for (Object rule : (List<?>) record.getOrDefault("rules", new ArrayList<Object>())) {
                String code = String.valueOf(((Map<?, ?>) rule).get("ruleCode"));
                assertTrue("DG-2022-ENERGY-DENSITY".equals(code) || "DG-2022-FIBER-DENSITY".equals(code),
                        "菜品层不应再出现脂肪判据：" + code);
            }
        }
        Map<?, ?> fatRatio = (Map<?, ?>) energyRatioOf(plan).get("脂肪");
        assertNotNull(fatRatio, "全天供能比校验应包含脂肪供能比");
        assertEquals(30.0, ((Number) fatRatio.get("max")).doubleValue(), 0.0001);
    }

    @Test
    void shouldApplyOnlyModelSelectionsFromProvidedSlots() {
        Map<String, Object> plan = plan(GoldFoodFixtures.load(), selectionClient());

        assertEquals("LLM_LIMITED", plan.get("selectionSource"));
        assertEquals("LLM_LIMITED", knowledgeOf(plan).get("selectionSource"));
        assertFalse(dishesOf(plan).isEmpty());
    }

    private Map<String, Object> plan(List<FoodDictionary> foods) {
        return plan(foods, new LlmClient("", "", "", 1000));
    }

    private Map<String, Object> plan(List<FoodDictionary> foods, LlmClient llmClient) {
        User user = new User();
        user.setId(7L);
        user.setFitnessGoal("维持");
        user.setDietaryPreferences("[]");
        user.setAllergies("[]");
        user.setHeight(BigDecimal.valueOf(175));
        user.setWeight(BigDecimal.valueOf(70));
        user.setBodyMetricHistory("[]");
        when(userMapper.selectById(7L)).thenReturn(user);
        when(dietService.calculateTarget(7L, DATE)).thenReturn(target());
        when(recommendationMapper.selectInteractions()).thenReturn(new ArrayList<FoodInteraction>());
        when(foodMapper.selectList(any(Wrapper.class))).thenReturn(foods);
        RecommendationService service = new RecommendationService(recommendationMapper, foodMapper, dietRecordMapper,
                fitnessRecordMapper, userMapper, dietService,
                new RagRecommendationService(foodMapper, new KnowledgeBaseLoader(), llmClient));
        return service.dailyPlan(7L, DATE);
    }

    private LlmClient selectionClient() {
        return new LlmClient("http://example.test", "test-key", "test-model", 1000) {
            @Override
            public boolean available() { return true; }

            @Override
            public String chat(String systemPrompt, String userPrompt) {
                if (!userPrompt.startsWith("候选槽位：")) return "模型依据候选菜谱生成个性化排序说明。";
                try {
                    ObjectMapper mapper = new ObjectMapper();
                    com.fasterxml.jackson.databind.JsonNode root = mapper.readTree(
                            userPrompt.substring("候选槽位：".length()));
                    java.util.Map<String, String> selected = new java.util.LinkedHashMap<String, String>();
                    java.util.Set<String> used = new java.util.HashSet<String>();
                    if (!chooseUnique(root.path("slots"), 0, used, selected)) return null;
                    java.util.Map<String, Object> result = new java.util.LinkedHashMap<String, Object>();
                    result.put("selections", selected);
                    return mapper.writeValueAsString(result);
                } catch (Exception exception) {
                    return null;
                }
            }
        };
    }

    private static boolean chooseUnique(com.fasterxml.jackson.databind.JsonNode slots, int index,
                                        java.util.Set<String> used, java.util.Map<String, String> selected) {
        if (index >= slots.size()) return true;
        com.fasterxml.jackson.databind.JsonNode slot = slots.get(index);
        for (com.fasterxml.jackson.databind.JsonNode candidate : slot.path("candidates")) {
            String name = candidate.path("dishName").asText();
            if (!used.add(name)) continue;
            selected.put(slot.path("slotId").asText(), name);
            if (chooseUnique(slots, index + 1, used, selected)) return true;
            selected.remove(slot.path("slotId").asText());
            used.remove(name);
        }
        return false;
    }

    private Map<String, Object> target() {
        Map<String, Object> target = new java.util.HashMap<String, Object>();
        target.put("calories", BigDecimal.valueOf(1800));
        target.put("protein", BigDecimal.valueOf(112.5));
        target.put("fat", BigDecimal.valueOf(50));
        target.put("carbs", BigDecimal.valueOf(225));
        return target;
    }

    @SuppressWarnings("unchecked")
    private Map<String, List<PlannedDish>> dishesOf(Map<String, Object> plan) {
        return (Map<String, List<PlannedDish>>) plan.get("dishes");
    }

    @SuppressWarnings("unchecked")
    private Map<String, List<RecommendationItem>> mealsOf(Map<String, Object> plan) {
        return (Map<String, List<RecommendationItem>>) plan.get("meals");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> knowledgeOf(Map<String, Object> plan) {
        return (Map<String, Object>) plan.get("knowledge");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> rangeChecksOf(Map<String, Object> plan) {
        return (Map<String, Object>) knowledgeOf(plan).get("rangeChecks");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> foodGroupOf(Map<String, Object> plan) {
        return (Map<String, Object>) rangeChecksOf(plan).get("foodGroup");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> energyRatioOf(Map<String, Object> plan) {
        return (Map<String, Object>) rangeChecksOf(plan).get("energyRatio");
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> adjustmentsOf(Map<String, Object> plan) {
        return (List<Map<String, Object>>) knowledgeOf(plan).get("candidateAdjustments");
    }

    private List<String> dishNames(Map<String, List<PlannedDish>> dishes) {
        List<String> names = new ArrayList<String>();
        for (List<PlannedDish> meal : dishes.values()) {
            for (PlannedDish dish : meal) {
                names.add(dish.getDishName());
            }
        }
        return names;
    }

    private List<FoodDictionary> baseFoods() {
        List<FoodDictionary> foods = new ArrayList<FoodDictionary>();
        foods.add(food(1L, "粳米", "主食", "清淡", 347, 7.5, 0.7, 78.1, 0.7));
        foods.add(food(2L, "小米", "主食", "清淡", 361, 9, 3.1, 75.1, 1.6));
        foods.add(food(3L, "韭菜", "蔬菜", "辛香", 25, 2.4, 0.4, 4.5, 0));
        foods.add(food(4L, "鸡蛋", "蛋白质", "清淡", 139, 13.1, 8.6, 2.4, 0));
        foods.add(food(5L, "豆油", "油脂", "香", 899, 0, 99.9, 0, 0));
        foods.add(food(6L, "酸奶", "乳制品", "酸甜", 70, 3.2, 1.9, 10, 0));
        foods.add(food(7L, "苹果", "水果", "甜", 53, 0.4, 0.2, 13.7, 1.7));
        foods.add(food(8L, "草莓", "水果", "甜", 32, 1, 0.2, 7.1, 1.1));
        foods.add(food(9L, "西兰花", "蔬菜", "清淡", 27, 3.5, 0.6, 3.7, 0));
        foods.add(food(10L, "大蒜（白皮）", "蔬菜", "辛香", 128, 4.5, 0.2, 27.6, 1.1));
        foods.add(food(11L, "橄榄油", "油脂", "香", 899, 0, 99.9, 0, 0));
        foods.add(food(12L, "番茄", "蔬菜", "酸甜", 15, 0.9, 0.2, 3.3, 0));
        foods.add(food(13L, "芝麻油", "油脂", "香", 898, 0, 99.7, 0.2, 0));
        foods.add(food(14L, "鳕鱼", "蛋白质", "鲜香", 88, 20.4, 0.5, 0.5, 0));
        return foods;
    }

    private FoodDictionary food(Long id, String name, String category, String taste, double calories,
                                double protein, double fat, double carbs, double fiber) {
        FoodDictionary food = new FoodDictionary();
        food.setId(id);
        food.setName(name);
        food.setCategory(category);
        food.setCuisine("中式");
        food.setTaste(taste);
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
