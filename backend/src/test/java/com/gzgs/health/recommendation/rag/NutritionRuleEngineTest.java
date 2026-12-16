package com.gzgs.health.recommendation.rag;

import com.gzgs.health.diet.entity.FoodDictionary;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NutritionRuleEngineTest {
    private final KnowledgeBaseLoader loader = new KnowledgeBaseLoader();

    @Test
    void shouldNotJudgeFatRatioAtDishLevel() {
        NutritionRuleEngine engine = engine();

        NutritionRuleEngine.DishVerdict lean = engine.judgeDish(loader.toDishChunk(dish(1L, "鸡胸肉", "蛋白质", 165, 31, 3.6, 0, 0)), "减脂");
        assertTrue(lean.withinRange());
        assertEquals(1.0, lean.getPenalty(), 0.0001);

        // 脂肪供能比只在全天层面校验：高脂但能量密度不高的食材与菜品不再被菜品层判据降权
        NutritionRuleEngine.DishVerdict fattyForLoss = engine.judgeDish(loader.toDishChunk(dish(2L, "三文鱼", "蛋白质", 208, 20.4, 13.4, 0, 0)), "减脂");
        assertTrue(fattyForLoss.withinRange());
        assertEquals(1.0, fattyForLoss.getPenalty(), 0.0001);

        NutritionRuleEngine.DishVerdict fattyForGain = engine.judgeDish(loader.toDishChunk(dish(2L, "三文鱼", "蛋白质", 208, 20.4, 13.4, 0, 0)), "增肌");
        assertEquals(1.0, fattyForGain.getPenalty(), 0.0001);
    }

    @Test
    void shouldApplyEnergyDensityAndFiberRules() {
        NutritionRuleEngine engine = engine();

        NutritionRuleEngine.DishVerdict nuts = engine.judgeDish(loader.toDishChunk(dish(3L, "杏仁", "坚果", 579, 21.2, 49.9, 21.6, 12.5)), "减脂");
        assertEquals(1, nuts.getHits().size());
        assertEquals("DG-2022-ENERGY-DENSITY", nuts.getHits().get(0).getRule().getCode());
        assertEquals(0.80, nuts.getPenalty(), 0.0001);

        NutritionRuleEngine.DishVerdict lowFiber = engine.judgeDish(loader.toDishChunk(dish(4L, "黄瓜", "蔬菜", 15, 0.7, 0.1, 3.6, 0.5)), "维持");
        assertEquals(0.95, lowFiber.getPenalty(), 0.0001);
        assertEquals("DG-2022-FIBER-DENSITY", lowFiber.getHits().get(0).getRule().getCode());

        // 菜品级纤维判据先把菜品类型映射成食物类别：素菜与汤按蔬菜判定，荤菜不参与
        assertEquals(0.95, engine.judgeDish(recipe("清炒西兰花", "素菜", 118, 6, 7.2, 8, 1.0), "维持").getPenalty(), 0.0001);
        assertEquals(0.95, engine.judgeDish(recipe("番茄鸡蛋汤", "汤", 119, 7, 7.6, 6, 0.9), "维持").getPenalty(), 0.0001);
        assertTrue(engine.judgeDish(recipe("西红柿炒蛋", "荤菜", 246, 15, 17, 9, 1.2), "维持").withinRange());
    }

    @Test
    void shouldCheckCookingOilGroupAgainstGuidelineRange() {
        NutritionRuleEngine engine = engine();
        Map<String, Object> checks = engine.checkPlan(totals(1800, 112.5, 50, 225), cookingOil(45), "维持");
        Map<?, ?> oil = (Map<?, ?>) ((Map<?, ?>) checks.get("foodGroup")).get("烹调油");
        assertEquals(false, oil.get("within"));
        assertEquals(25.0, ((Number) oil.get("min")).doubleValue(), 0.0001);
        assertEquals(30.0, ((Number) oil.get("max")).doubleValue(), 0.0001);
        assertTrue(((List<?>) checks.get("tips")).stream()
                .anyMatch((tip) -> String.valueOf(tip).contains("烹调油")));

        Map<String, Object> within = engine.checkPlan(totals(1800, 112.5, 50, 225), cookingOil(28), "维持");
        assertEquals(true, ((Map<?, ?>) ((Map<?, ?>) within.get("foodGroup")).get("烹调油")).get("within"));
    }

    private Map<String, BigDecimal> cookingOil(double grams) {
        Map<String, BigDecimal> groups = new LinkedHashMap<String, BigDecimal>();
        groups.put("烹调油", BigDecimal.valueOf(grams));
        return groups;
    }

    private KnowledgeChunk recipe(String name, String dishType, double calories, double protein, double fat,
                                  double carbs, double fiber) {
        Recipe recipe = new Recipe();
        recipe.setName(name);
        recipe.setDishType(dishType);
        recipe.setCuisine("中式");
        recipe.setTaste("清淡");
        recipe.setNutrition(calories, protein, fat, carbs, fiber);
        return loader.toRecipeChunk(recipe);
    }

    @Test
    void shouldCheckEnergyRatioAndFoodGroupAgainstRanges() {
        NutritionRuleEngine engine = engine();
        Map<String, BigDecimal> totals = totals(1800, 112.5, 50, 225);
        Map<String, BigDecimal> groups = new LinkedHashMap<String, BigDecimal>();
        groups.put("谷类", BigDecimal.valueOf(450));
        groups.put("蔬菜", BigDecimal.valueOf(400));

        Map<String, Object> checks = engine.checkPlan(totals, groups, "维持");
        Map<?, ?> ratio = (Map<?, ?>) checks.get("energyRatio");
        assertEquals(true, ((Map<?, ?>) ratio.get("脂肪")).get("within"));
        assertEquals(true, ((Map<?, ?>) ratio.get("碳水化合物")).get("within"));
        assertEquals(true, ((Map<?, ?>) ratio.get("蛋白质")).get("within"));

        Map<?, ?> group = (Map<?, ?>) checks.get("foodGroup");
        assertEquals(false, ((Map<?, ?>) group.get("谷类")).get("within"));
        assertEquals(true, ((Map<?, ?>) group.get("蔬菜")).get("within"));
        assertFalse(((List<?>) checks.get("tips")).isEmpty());

        Map<String, Object> highFat = engine.checkPlan(totals(1800, 112.5, 90, 135), groups, "维持");
        Map<?, ?> highFatRatio = (Map<?, ?>) ((Map<?, ?>) highFat.get("energyRatio")).get("脂肪");
        assertEquals(false, highFatRatio.get("within"));
    }

    @Test
    void shouldReportMissingFoodGroupsAsZero() {
        NutritionRuleEngine engine = engine();
        Map<String, BigDecimal> groups = new LinkedHashMap<String, BigDecimal>();
        groups.put("烹调油", BigDecimal.valueOf(28));

        Map<String, Object> checks = engine.checkPlan(totals(1800, 112.5, 50, 225), groups, "维持");
        Map<?, ?> grain = (Map<?, ?>) ((Map<?, ?>) checks.get("foodGroup")).get("谷类");
        assertEquals(0.0, ((Number) grain.get("value")).doubleValue(), 0.0001);
        assertEquals(false, grain.get("within"));
    }

    private NutritionRuleEngine engine() {
        List<FoodDictionary> foods = new ArrayList<FoodDictionary>();
        foods.add(dish(1L, "鸡胸肉", "蛋白质", 165, 31, 3.6, 0, 0));
        foods.add(dish(2L, "三文鱼", "蛋白质", 208, 20.4, 13.4, 0, 0));
        foods.add(dish(3L, "杏仁", "坚果", 579, 21.2, 49.9, 21.6, 12.5));
        foods.add(dish(4L, "黄瓜", "蔬菜", 15, 0.7, 0.1, 3.6, 0.5));
        return new NutritionRuleEngine(loader.load(foods));
    }

    private Map<String, BigDecimal> totals(double calories, double protein, double fat, double carbs) {
        Map<String, BigDecimal> totals = new LinkedHashMap<String, BigDecimal>();
        totals.put("calories", BigDecimal.valueOf(calories));
        totals.put("protein", BigDecimal.valueOf(protein));
        totals.put("fat", BigDecimal.valueOf(fat));
        totals.put("carbs", BigDecimal.valueOf(carbs));
        return totals;
    }

    private FoodDictionary dish(Long id, String name, String category, double calories, double protein,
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
