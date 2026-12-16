package com.gzgs.health.recommendation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.gzgs.health.common.BusinessException;
import com.gzgs.health.common.JsonUtils;
import com.gzgs.health.diet.entity.DietRecord;
import com.gzgs.health.diet.entity.FoodDictionary;
import com.gzgs.health.diet.mapper.DietRecordMapper;
import com.gzgs.health.diet.mapper.FoodDictionaryMapper;
import com.gzgs.health.diet.service.DietService;
import com.gzgs.health.fitness.entity.FitnessRecord;
import com.gzgs.health.fitness.mapper.FitnessRecordMapper;
import com.gzgs.health.recommendation.entity.FoodInteraction;
import com.gzgs.health.recommendation.entity.RecommendationItem;
import com.gzgs.health.recommendation.mapper.RecommendationMapper;
import com.gzgs.health.recommendation.rag.NutritionRuleEngine;
import com.gzgs.health.recommendation.rag.PlannedDish;
import com.gzgs.health.recommendation.rag.RagRecommendationService;
import com.gzgs.health.recommendation.rag.Recipe;
import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.mapper.UserMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class RecommendationService {
    /** 餐次与菜品角色槽位：三餐递进 + 晚餐配汤 + 加餐两道 */
    private static final Map<String, List<String>> MEAL_SLOTS = new LinkedHashMap<String, List<String>>();
    /** 餐次热量份额：早 25%、午 35%、晚 30%、加餐 10% */
    private static final Map<String, Double> MEAL_ENERGY_SHARE = new LinkedHashMap<String, Double>();
    private static final double COOKING_OIL_FALLBACK_MAX = 30;
    private static final int MAX_FAT_REPLACEMENTS = 3;

    static {
        MEAL_SLOTS.put("早餐", Arrays.asList("主食", "荤菜"));
        MEAL_SLOTS.put("午餐", Arrays.asList("主食", "荤菜", "素菜"));
        MEAL_SLOTS.put("晚餐", Arrays.asList("主食", "荤菜", "素菜", "汤"));
        MEAL_SLOTS.put("加餐", Arrays.asList("加餐", "加餐"));
        MEAL_ENERGY_SHARE.put("早餐", 0.25);
        MEAL_ENERGY_SHARE.put("午餐", 0.35);
        MEAL_ENERGY_SHARE.put("晚餐", 0.30);
        MEAL_ENERGY_SHARE.put("加餐", 0.10);
    }

    private final RecommendationMapper recommendationMapper;
    private final FoodDictionaryMapper foodMapper;
    private final DietRecordMapper dietRecordMapper;
    private final FitnessRecordMapper fitnessRecordMapper;
    private final UserMapper userMapper;
    private final DietService dietService;
    private final RagRecommendationService ragService;

    public RecommendationService(RecommendationMapper recommendationMapper, FoodDictionaryMapper foodMapper,
                                 DietRecordMapper dietRecordMapper, FitnessRecordMapper fitnessRecordMapper,
                                 UserMapper userMapper, DietService dietService, RagRecommendationService ragService) {
        this.recommendationMapper = recommendationMapper;
        this.foodMapper = foodMapper;
        this.dietRecordMapper = dietRecordMapper;
        this.fitnessRecordMapper = fitnessRecordMapper;
        this.userMapper = userMapper;
        this.dietService = dietService;
        this.ragService = ragService;
    }

    public Map<String, Object> dailyPlan(Long userId, LocalDate date) {
        User user = requireUser(userId);
        LocalDate targetDate = date == null ? LocalDate.now() : date;
        Map<String, Object> target = dietService.calculateTarget(userId, targetDate);
        List<String> preferences = JsonUtils.toStringList(user.getDietaryPreferences(), new ArrayList<String>());
        List<String> allergies = JsonUtils.toStringList(user.getAllergies(), new ArrayList<String>());
        List<FoodDictionary> foods = foodMapper.selectList(new LambdaQueryWrapper<FoodDictionary>()
                .eq(FoodDictionary::getStatus, 1).eq(FoodDictionary::getIsTemplate, 0));
        Map<Long, FoodDictionary> foodById = new LinkedHashMap<Long, FoodDictionary>();
        for (FoodDictionary food : foods) {
            foodById.put(food.getId(), food);
        }
        List<FoodInteraction> interactions = recommendationMapper.selectInteractions();
        Map<Long, Map<Long, Double>> userItems = new HashMap<Long, Map<Long, Double>>();
        for (FoodInteraction interaction : interactions) {
            if (!userItems.containsKey(interaction.getUserId())) userItems.put(interaction.getUserId(), new HashMap<Long, Double>());
            userItems.get(interaction.getUserId()).put(interaction.getFoodId(), interaction.getScore().doubleValue());
        }
        Map<Long, Double> userVector = userItems.get(userId);
        if (userVector == null) userVector = new HashMap<Long, Double>();
        boolean collaborative = hasCollaborativeSignal(userId, userVector, userItems);
        List<Map<String, Object>> adjustments = new ArrayList<Map<String, Object>>();
        // 最终推荐以复合菜品输出；菜谱库无法组配时才回退到食材级方案，保证接口始终可用
        Map<String, Object> plan = buildDishPlan(user, targetDate, target, foodById, preferences, allergies,
                userItems, userVector, collaborative, adjustments);
        if (plan == null) {
            plan = buildIngredientPlan(user, targetDate, target, foods, allergies, preferences, userItems, userVector,
                    collaborative, adjustments);
        }
        Map<String, List<RecommendationItem>> meals = mealsOf(plan);
        Map<String, List<PlannedDish>> dishes = dishesOf(plan);
        Map<String, BigDecimal> groups = hasDishes(dishes) ? groupGrams(dishes, foodById) : groupGrams(meals);
        plan.put("knowledge", ragService.explain(user, targetDate, target, meals, dishes, totalsOf(plan), groups,
                adjustments, !collaborative, String.valueOf(plan.get("selectionSource"))));
        return plan;
    }

    /**
     * 菜品级方案：先给菜谱打协同过滤 + 口味 + 健身目标 + 热度分，按餐次槽位组餐（全天不重复），
     * 再按餐次热量份额求解每道菜每种食材的克数，最后做全天烹调油与脂肪供能比校验。
     * 菜谱库中没有任何可组配菜品时返回 null，由调用方回退到食材级方案。
     */
    private Map<String, Object> buildDishPlan(User user, LocalDate date, Map<String, Object> target,
                                             Map<Long, FoodDictionary> foodById, List<String> preferences,
                                             List<String> allergies, Map<Long, Map<Long, Double>> userItems,
                                             Map<Long, Double> userVector, boolean collaborative,
                                             List<Map<String, Object>> adjustments) {
        String goal = user.getFitnessGoal();
        List<PlannedDish> candidates = new ArrayList<PlannedDish>();
        for (Recipe recipe : ragService.recipes()) {
            FoodDictionary allergen = allergicIngredient(recipe, foodById, allergies);
            if (allergen != null) {
                adjustments.add(excludedDish(recipe, allergen));
                continue;
            }
            double cf = dishCollaborativeScore(recipe, user.getId(), userVector, userItems);
            double preference = dishPreferenceScore(recipe, foodById, preferences, goal);
            double goalValue = dishGoalScore(recipe, foodById, goal);
            double popularity = dishPopularityScore(recipe, foodById, userItems);
            double base = cf * 0.50 + preference * 0.25 + goalValue * 0.15 + popularity * 0.10;
            NutritionRuleEngine.DishVerdict verdict = ragService.judgeRecipe(recipe, goal);
            if (!verdict.withinRange()) {
                adjustments.add(downgradeDish(recipe, verdict));
            }
            PlannedDish candidate = new PlannedDish(recipe);
            candidate.setScore(BigDecimal.valueOf(base * verdict.getPenalty()).setScale(4, RoundingMode.HALF_UP).doubleValue());
            candidate.setPenalty(verdict.getPenalty());
            candidate.setReason(dishReason(cf, preference, verdict));
            candidates.add(candidate);
        }
        if (candidates.isEmpty()) {
            return null;
        }
        candidates.sort((left, right) -> Double.compare(right.getScore(), left.getScore()));
        RagRecommendationService.DishSelection selection = ragService.selectDishSlots(user, candidates, MEAL_SLOTS);
        boolean useModelSelection = selection.isModelApplied()
                && validModelSelection(selection.getSelections(), candidates);
        String selectionSource = useModelSelection ? selection.getSource() : "RULE_FALLBACK";
        Map<String, List<PlannedDish>> dishes = emptyDishes();
        Set<String> used = new HashSet<String>();
        for (Map.Entry<String, List<String>> slot : MEAL_SLOTS.entrySet()) {
            for (int index = 0; index < slot.getValue().size(); index++) {
                String dishType = slot.getValue().get(index);
                PlannedDish chosen = useModelSelection
                        ? chooseSelectedDish(candidates, dishType, slot.getKey(), used,
                        selection.getSelections().get(RagRecommendationService.slotId(slot.getKey(), index)))
                        : chooseDish(candidates, dishType, slot.getKey(), used);
                if (chosen == null) {
                    continue;
                }
                used.add(chosen.getDishName());
                dishes.get(slot.getKey()).add(placeDish(chosen, slot.getKey()));
            }
        }
        if (!hasDishes(dishes)) {
            return null;
        }
        solveDishPortions(dishes, target, foodById);
        replaceFattyDish(dishes, candidates, target, foodById, used, adjustments);
        improveProteinIfNeeded(dishes, target, foodById);
        Map<String, BigDecimal> totals = dishTotals(dishes);
        Map<String, Object> checks = dishChecks(totals, target, dishes);
        String method = collaborative ? "菜品级协同过滤 + 营养规则引擎" : "菜品级偏好与营养规则（无有效协同邻居）";
        return planResult(user, date, target, !collaborative, totals, emptyMeals(), dishes, checks, method,
                selectionSource);
    }

    private boolean validModelSelection(Map<String, String> selections, List<PlannedDish> candidates) {
        Set<String> used = new HashSet<String>();
        for (Map.Entry<String, List<String>> slot : MEAL_SLOTS.entrySet()) {
            for (int index = 0; index < slot.getValue().size(); index++) {
                String dishType = slot.getValue().get(index);
                boolean hasCandidate = false;
                for (PlannedDish candidate : candidates) {
                    if (dishType.equals(candidate.getDishType())) {
                        hasCandidate = true;
                        break;
                    }
                }
                if (!hasCandidate) continue;
                String dishName = selections.get(RagRecommendationService.slotId(slot.getKey(), index));
                PlannedDish selected = chooseSelectedDish(candidates, dishType, slot.getKey(), used, dishName);
                if (selected == null) return false;
                used.add(selected.getDishName());
            }
        }
        return true;
    }

    private PlannedDish chooseSelectedDish(List<PlannedDish> candidates, String dishType, String mealType,
                                           Set<String> used, String selectedName) {
        if (selectedName == null) return null;
        for (PlannedDish candidate : candidates) {
            if (used.contains(candidate.getDishName()) || !selectedName.equals(candidate.getDishName())
                    || !dishType.equals(candidate.getDishType())) continue;
            if (candidate.recipe().appliesTo(mealType)) return candidate;
        }
        for (PlannedDish candidate : candidates) {
            if (used.contains(candidate.getDishName()) || !selectedName.equals(candidate.getDishName())
                    || !dishType.equals(candidate.getDishType())) continue;
            return candidate;
        }
        return null;
    }

    /** 在不突破热量和脂肪上限的前提下，最多给每份瘦蛋白食材追加50g，补足80%蛋白下限。 */
    private void improveProteinIfNeeded(Map<String, List<PlannedDish>> dishes, Map<String, Object> target,
                                        Map<Long, FoodDictionary> foodById) {
        double targetProtein = value(target.get("protein")) * 0.80;
        double maxCalories = value(target.get("calories")) * 1.20;
        double maxFat = value(target.get("fat")) * 1.25;
        Map<String, BigDecimal> totals = dishTotals(dishes);
        while (totals.get("protein").doubleValue() < targetProtein) {
            PlannedDish bestDish = null;
            PlannedDish.Ingredient bestIngredient = null;
            FoodDictionary bestFood = null;
            double bestDensity = -1;
            for (PlannedDish dish : allDishes(dishes)) {
                for (PlannedDish.Ingredient ingredient : dish.getIngredients()) {
                    FoodDictionary food = foodById.get(ingredient.foodId());
                    if (food == null || food.getProtein() == null || food.getCalories() == null
                            || food.getProtein().doubleValue() < 8
                            || ingredient.getGrams().doubleValue() >= ingredient.baseGrams().doubleValue() + 50) {
                        continue;
                    }
                    double density = food.getProtein().doubleValue() / Math.max(1, food.getCalories().doubleValue());
                    if (density > bestDensity) {
                        bestDensity = density;
                        bestDish = dish;
                        bestIngredient = ingredient;
                        bestFood = food;
                    }
                }
            }
            if (bestDish == null) break;
            double addedCalories = bestFood.getCalories().doubleValue() * 0.10;
            double addedFat = bestFood.getFat() == null ? 0 : bestFood.getFat().doubleValue() * 0.10;
            if (totals.get("calories").doubleValue() + addedCalories > maxCalories
                    || totals.get("fat").doubleValue() + addedFat > maxFat) break;
            bestIngredient.setGrams(bestIngredient.getGrams().add(BigDecimal.TEN));
            bestDish.recalculate(foodById);
            totals = dishTotals(dishes);
        }
    }

    /** 每个餐次槽位取该类型下得分最高且全天未使用过的菜品；放宽为同类型任意菜品，仍无则跳过该槽位 */
    private PlannedDish chooseDish(List<PlannedDish> candidates, String dishType, String mealType, Set<String> used) {
        for (PlannedDish candidate : candidates) {
            if (used.contains(candidate.getDishName()) || !dishType.equals(candidate.getDishType())) continue;
            if (candidate.recipe().appliesTo(mealType)) return candidate;
        }
        for (PlannedDish candidate : candidates) {
            if (used.contains(candidate.getDishName()) || !dishType.equals(candidate.getDishType())) continue;
            return candidate;
        }
        return null;
    }

    private PlannedDish placeDish(PlannedDish candidate, String mealType) {
        PlannedDish dish = new PlannedDish(candidate.recipe());
        dish.setMealType(mealType);
        dish.setScore(candidate.getScore());
        dish.setPenalty(candidate.getPenalty());
        dish.setReason(candidate.getReason());
        return dish;
    }

    /** 按餐次热量份额缩放每道菜的食材克数，并把全天烹调油钳制到膳食指南区间内 */
    private void solveDishPortions(Map<String, List<PlannedDish>> dishes, Map<String, Object> target,
                                   Map<Long, FoodDictionary> foodById) {
        double targetCalories = value(target.get("calories"));
        for (Map.Entry<String, List<PlannedDish>> meal : dishes.entrySet()) {
            scaleMeal(meal.getKey(), meal.getValue(), targetCalories, foodById);
        }
        clampCookingOil(dishes, foodById);
    }

    private void scaleMeal(String mealType, List<PlannedDish> meal, double targetCalories,
                           Map<Long, FoodDictionary> foodById) {
        if (meal.isEmpty()) {
            return;
        }
        Double share = MEAL_ENERGY_SHARE.get(mealType);
        double baseCalories = 0;
        for (PlannedDish dish : meal) {
            baseCalories += dish.recipe().getCalories();
        }
        double factor = baseCalories <= 0 ? 1
                : Math.max(0.40, Math.min(2.50, targetCalories * (share == null ? 0 : share) / baseCalories));
        for (PlannedDish dish : meal) {
            scaleDish(dish, factor, foodById);
        }
    }

    /** 食材克数 = 菜谱基准克数 × 缩放系数，四舍五入到整数克并保留最低用量 */
    private void scaleDish(PlannedDish dish, double factor, Map<Long, FoodDictionary> foodById) {
        dish.getIngredients().clear();
        for (Recipe.Ingredient ingredient : dish.recipe().getIngredients()) {
            FoodDictionary food = foodById.get(ingredient.getFoodId());
            dish.getIngredients().add(new PlannedDish.Ingredient(ingredient.getFoodId(), ingredient.getFoodName(),
                    ingredient.getGrams(), scaledGrams(ingredient.getGrams(), factor, minimumGrams(food))));
        }
        dish.recalculate(foodById);
    }

    private static BigDecimal scaledGrams(BigDecimal baseGrams, double factor, int minimum) {
        long grams = Math.round(baseGrams.doubleValue() * factor);
        return BigDecimal.valueOf(Math.max(minimum, grams));
    }

    /** 烹调油与坚果按最低 1g 保留，其余食材最低 5g */
    private static int minimumGrams(FoodDictionary food) {
        if (food == null) {
            return 5;
        }
        return "油脂".equals(food.getCategory()) || "坚果".equals(food.getCategory()) ? 1 : 5;
    }

    /** 全天烹调油超过膳食指南上限时按比例下调，单道菜用油不低于基准配方的一半 */
    private void clampCookingOil(Map<String, List<PlannedDish>> dishes, Map<Long, FoodDictionary> foodById) {
        double total = cookingOilGrams(dishes, foodById);
        Double max = ragService.upperBound("plan-group:烹调油");
        double limit = max == null ? COOKING_OIL_FALLBACK_MAX : max;
        if (total <= limit || total <= 0) {
            return;
        }
        double factor = limit / total;
        for (PlannedDish dish : allDishes(dishes)) {
            for (PlannedDish.Ingredient ingredient : dish.getIngredients()) {
                FoodDictionary food = foodById.get(ingredient.foodId());
                if (food == null || !"油脂".equals(food.getCategory())) continue;
                double adjusted = Math.max(oilFloor(ingredient), ingredient.getGrams().doubleValue() * factor);
                ingredient.setGrams(BigDecimal.valueOf(Math.round(adjusted)));
            }
            dish.recalculate(foodById);
        }
        trimCookingOil(dishes, foodById, limit);
    }

    /** 取整后仍超出上限时，从用量最多的油脂食材逐克下调，直到落入区间或触及单道下限 */
    private void trimCookingOil(Map<String, List<PlannedDish>> dishes, Map<Long, FoodDictionary> foodById,
                                double limit) {
        for (int guard = 0; guard < 200 && cookingOilGrams(dishes, foodById) > limit; guard++) {
            PlannedDish owner = null;
            PlannedDish.Ingredient target = null;
            for (PlannedDish dish : allDishes(dishes)) {
                for (PlannedDish.Ingredient ingredient : dish.getIngredients()) {
                    FoodDictionary food = foodById.get(ingredient.foodId());
                    if (food == null || !"油脂".equals(food.getCategory())) continue;
                    if (ingredient.getGrams().doubleValue() <= oilFloor(ingredient) + 0.5) continue;
                    if (target == null || ingredient.getGrams().compareTo(target.getGrams()) > 0) {
                        owner = dish;
                        target = ingredient;
                    }
                }
            }
            if (target == null) {
                return;
            }
            target.setGrams(target.getGrams().subtract(BigDecimal.ONE));
            owner.recalculate(foodById);
        }
    }

    /** 单道菜的用油下限：不低于基准配方的一半，且至少 1g */
    private static double oilFloor(PlannedDish.Ingredient ingredient) {
        return Math.max(1, ingredient.baseGrams().doubleValue() * 0.5);
    }

    private double cookingOilGrams(Map<String, List<PlannedDish>> dishes, Map<Long, FoodDictionary> foodById) {
        double total = 0;
        for (PlannedDish dish : allDishes(dishes)) {
            for (PlannedDish.Ingredient ingredient : dish.getIngredients()) {
                FoodDictionary food = foodById.get(ingredient.foodId());
                if (food != null && "油脂".equals(food.getCategory())) {
                    total += ingredient.getGrams().doubleValue();
                }
            }
        }
        return total;
    }

    /** 全天脂肪供能比超出可接受范围时，把脂肪最高的荤菜换成同类型低脂候选（每餐次最多一道、全天最多三道） */
    private void replaceFattyDish(Map<String, List<PlannedDish>> dishes, List<PlannedDish> candidates,
                                  Map<String, Object> target, Map<Long, FoodDictionary> foodById, Set<String> used,
                                  List<Map<String, Object>> adjustments) {
        int replaced = 0;
        for (String mealType : MEAL_SLOTS.keySet()) {
            if (replaced >= MAX_FAT_REPLACEMENTS || !fatRatioBeyondLimit(dishes)) {
                break;
            }
            List<PlannedDish> meal = dishes.get(mealType);
            PlannedDish current = fattestMeatDish(meal);
            if (current == null) {
                continue;
            }
            PlannedDish alternative = findLighterDish(candidates, current, mealType, used);
            if (alternative == null) {
                continue;
            }
            meal.set(meal.indexOf(current), placeDish(alternative, mealType));
            // 被替换掉的菜品保留在已用集合里，避免同一轮里又被放回其他餐次
            used.add(alternative.getDishName());
            scaleMeal(mealType, meal, value(target.get("calories")), foodById);
            adjustments.add(replacementDish(current, alternative, fatRatio(dishes)));
            replaced++;
        }
        clampCookingOil(dishes, foodById);
    }

    private PlannedDish fattestMeatDish(List<PlannedDish> meal) {
        PlannedDish fattest = null;
        for (PlannedDish dish : meal) {
            if (!"荤菜".equals(dish.getDishType())) continue;
            if (fattest == null || dish.getFat().compareTo(fattest.getFat()) > 0) fattest = dish;
        }
        return fattest;
    }

    /** 候选已按得分降序排列，取第一个脂肪更低的同类型同餐次菜品 */
    private PlannedDish findLighterDish(List<PlannedDish> candidates, PlannedDish current, String mealType,
                                        Set<String> used) {
        for (PlannedDish candidate : candidates) {
            if (used.contains(candidate.getDishName())) continue;
            if (!current.getDishType().equals(candidate.getDishType())) continue;
            if (!candidate.recipe().appliesTo(mealType)) continue;
            if (candidate.recipe().getFat() >= current.recipe().getFat()) continue;
            return candidate;
        }
        return null;
    }

    private boolean fatRatioBeyondLimit(Map<String, List<PlannedDish>> dishes) {
        Double max = ragService.upperBound("plan-fat-ratio");
        return max != null && fatRatio(dishes) > max;
    }

    private double fatRatio(Map<String, List<PlannedDish>> dishes) {
        Map<String, BigDecimal> totals = dishTotals(dishes);
        double calories = totals.get("calories").doubleValue();
        return calories <= 0 ? 0 : totals.get("fat").doubleValue() * 9 / calories * 100;
    }

    private FoodDictionary allergicIngredient(Recipe recipe, Map<Long, FoodDictionary> foodById, List<String> allergies) {
        for (Recipe.Ingredient ingredient : recipe.getIngredients()) {
            FoodDictionary food = foodById.get(ingredient.getFoodId());
            if (food != null && ragService.isAllergenic(food, allergies)) {
                return food;
            }
        }
        return null;
    }

    private double dishCollaborativeScore(Recipe recipe, Long userId, Map<Long, Double> userVector,
                                          Map<Long, Map<Long, Double>> userItems) {
        double total = 0;
        double weight = 0;
        for (Recipe.Ingredient ingredient : recipe.getIngredients()) {
            double grams = ingredient.getGrams().doubleValue();
            total += grams * collaborativeScore(ingredient.getFoodId(), userId, userVector, userItems);
            weight += grams;
        }
        return weight <= 0 ? 0 : total / weight;
    }

    private double dishPreferenceScore(Recipe recipe, Map<Long, FoodDictionary> foodById, List<String> preferences,
                                       String goal) {
        if (preferences.isEmpty()) return 0;
        double score = 0;
        for (String preference : preferences) {
            if (contains(recipe.getDishType(), preference) || contains(recipe.getCuisine(), preference)
                    || contains(recipe.getTaste(), preference)) {
                score += 1;
            } else {
                for (Recipe.Ingredient ingredient : recipe.getIngredients()) {
                    FoodDictionary food = foodById.get(ingredient.getFoodId());
                    if (food != null && (contains(food.getCategory(), preference) || contains(food.getTaste(), preference))) {
                        score += 0.5;
                        break;
                    }
                }
            }
            if (contains(preference, goal)) score += 0.5;
        }
        return Math.min(1, score / Math.max(1, preferences.size()));
    }

    private double dishGoalScore(Recipe recipe, Map<Long, FoodDictionary> foodById, String goal) {
        double total = 0;
        double weight = 0;
        for (Recipe.Ingredient ingredient : recipe.getIngredients()) {
            FoodDictionary food = foodById.get(ingredient.getFoodId());
            if (food == null) continue;
            double grams = ingredient.getGrams().doubleValue();
            total += grams * goalScore(food, goal);
            weight += grams;
        }
        return weight <= 0 ? 0.2 : total / weight;
    }

    private double dishPopularityScore(Recipe recipe, Map<Long, FoodDictionary> foodById,
                                       Map<Long, Map<Long, Double>> userItems) {
        double total = 0;
        double weight = 0;
        for (Recipe.Ingredient ingredient : recipe.getIngredients()) {
            double grams = ingredient.getGrams().doubleValue();
            total += grams * popularityScore(ingredient.getFoodId(), userItems);
            weight += grams;
        }
        return weight <= 0 ? 0 : total / weight;
    }

    private String dishReason(double collaborative, double preference, NutritionRuleEngine.DishVerdict verdict) {
        String reason = collaborative > 0 ? "根据相似饮食历史的食材组合推荐"
                : preference > 0 ? "根据口味偏好与健身目标推荐" : "根据营养词典与健身目标推荐";
        return verdict.withinRange() ? reason : reason + "；" + reasonOf(verdict);
    }

    private Map<String, Object> excludedDish(Recipe recipe, FoodDictionary allergen) {
        Map<String, Object> record = new LinkedHashMap<String, Object>();
        record.put("foodName", recipe.getName());
        record.put("category", recipe.getDishType());
        record.put("action", "剔除");
        record.put("reason", "配方含忌口食材" + allergen.getName() + "，整道菜不进入候选");
        return record;
    }

    private Map<String, Object> downgradeDish(Recipe recipe, NutritionRuleEngine.DishVerdict verdict) {
        Map<String, Object> record = new LinkedHashMap<String, Object>();
        record.put("foodName", recipe.getName());
        record.put("category", recipe.getDishType());
        record.put("action", "降权");
        record.put("factor", verdict.getPenalty());
        record.put("rules", ruleMaps(verdict));
        record.put("reason", reasonOf(verdict));
        return record;
    }

    private Map<String, Object> replacementDish(PlannedDish current, PlannedDish alternative, double fatRatio) {
        Map<String, Object> record = new LinkedHashMap<String, Object>();
        record.put("foodName", current.getDishName());
        record.put("category", current.getDishType());
        record.put("action", "替换");
        record.put("replacedBy", alternative.getDishName());
        record.put("reason", "全天脂肪供能比实测"
                + BigDecimal.valueOf(fatRatio).setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
                + "%E，超出可接受范围；已替换为同类型脂肪更低的菜品");
        return record;
    }

    private Map<String, BigDecimal> dishTotals(Map<String, List<PlannedDish>> dishes) {
        BigDecimal calories = BigDecimal.ZERO;
        BigDecimal protein = BigDecimal.ZERO;
        BigDecimal fat = BigDecimal.ZERO;
        BigDecimal carbs = BigDecimal.ZERO;
        for (PlannedDish dish : allDishes(dishes)) {
            calories = calories.add(dish.getCalories());
            protein = protein.add(dish.getProtein());
            fat = fat.add(dish.getFat());
            carbs = carbs.add(dish.getCarbs());
        }
        Map<String, BigDecimal> totals = new LinkedHashMap<String, BigDecimal>();
        totals.put("calories", calories);
        totals.put("protein", protein);
        totals.put("fat", fat);
        totals.put("carbs", carbs);
        return totals;
    }

    private Map<String, Object> dishChecks(Map<String, BigDecimal> totals, Map<String, Object> target,
                                           Map<String, List<PlannedDish>> dishes) {
        double targetCalories = value(target.get("calories"));
        double targetProtein = value(target.get("protein"));
        double targetFat = value(target.get("fat"));
        Set<Long> ingredients = new HashSet<Long>();
        for (PlannedDish dish : allDishes(dishes)) {
            for (PlannedDish.Ingredient ingredient : dish.getIngredients()) {
                ingredients.add(ingredient.foodId());
            }
        }
        Map<String, Object> checks = new LinkedHashMap<String, Object>();
        checks.put("caloriesWithin20Percent", Math.abs(totals.get("calories").doubleValue() - targetCalories) <= targetCalories * 0.20);
        checks.put("proteinSufficient", totals.get("protein").doubleValue() >= targetProtein * 0.80);
        checks.put("fatWithinRange", totals.get("fat").doubleValue() <= targetFat * 1.25);
        checks.put("mealDiversity", ingredients.size() >= 7);
        checks.put("allergyFiltered", true);
        return checks;
    }

    private Map<String, BigDecimal> groupGrams(Map<String, List<PlannedDish>> dishes, Map<Long, FoodDictionary> foodById) {
        Map<String, BigDecimal> grams = new LinkedHashMap<String, BigDecimal>();
        for (PlannedDish dish : allDishes(dishes)) {
            for (PlannedDish.Ingredient ingredient : dish.getIngredients()) {
                FoodDictionary food = foodById.get(ingredient.foodId());
                if (food == null) continue;
                String group = groupOf(food);
                if (group == null) continue;
                BigDecimal current = grams.get(group);
                grams.put(group, current == null ? ingredient.getGrams() : current.add(ingredient.getGrams()));
            }
        }
        return grams;
    }

    private static List<PlannedDish> allDishes(Map<String, List<PlannedDish>> dishes) {
        List<PlannedDish> all = new ArrayList<PlannedDish>();
        for (List<PlannedDish> meal : dishes.values()) {
            all.addAll(meal);
        }
        return all;
    }

    private static boolean hasDishes(Map<String, List<PlannedDish>> dishes) {
        return !allDishes(dishes).isEmpty();
    }

    private static Map<String, List<PlannedDish>> emptyDishes() {
        Map<String, List<PlannedDish>> dishes = new LinkedHashMap<String, List<PlannedDish>>();
        for (String meal : MEAL_SLOTS.keySet()) {
            dishes.put(meal, new ArrayList<PlannedDish>());
        }
        return dishes;
    }

    private static Map<String, List<RecommendationItem>> emptyMeals() {
        Map<String, List<RecommendationItem>> meals = new LinkedHashMap<String, List<RecommendationItem>>();
        for (String meal : MEAL_SLOTS.keySet()) {
            meals.put(meal, new ArrayList<RecommendationItem>());
        }
        return meals;
    }

    private Map<String, Object> planResult(User user, LocalDate date, Map<String, Object> target, boolean coldStart,
                                           Map<String, BigDecimal> totals, Map<String, List<RecommendationItem>> meals,
                                           Map<String, List<PlannedDish>> dishes, Map<String, Object> checks,
                                           String method) {
        return planResult(user, date, target, coldStart, totals, meals, dishes, checks, method, "RULE_FALLBACK");
    }

    private Map<String, Object> planResult(User user, LocalDate date, Map<String, Object> target, boolean coldStart,
                                           Map<String, BigDecimal> totals, Map<String, List<RecommendationItem>> meals,
                                           Map<String, List<PlannedDish>> dishes, Map<String, Object> checks,
                                           String method, String selectionSource) {
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("date", date);
        result.put("method", method);
        result.put("coldStart", coldStart);
        result.put("fitnessGoal", user.getFitnessGoal());
        result.put("target", target);
        result.put("totals", totals);
        result.put("meals", meals);
        result.put("dishes", dishes);
        result.put("ruleChecks", checks);
        result.put("selectionSource", selectionSource);
        return result;
    }

    private static double value(Object number) {
        if (number instanceof Number) {
            return ((Number) number).doubleValue();
        }
        try {
            return Double.parseDouble(String.valueOf(number));
        } catch (Exception exception) {
            return 0;
        }
    }

    private RecommendationItem choose(List<RecommendationItem> scored, String category, List<Long> used) {
        for (RecommendationItem item : scored) {
            if (item.getCategory().equals(category) && !used.contains(item.getFoodId())) return copyItem(item);
        }
        for (RecommendationItem item : scored) {
            if (!used.contains(item.getFoodId())) return copyItem(item);
        }
        return null;
    }

    private Map<String, Object> buildIngredientPlan(User user, LocalDate date, Map<String, Object> target,
                                                    List<FoodDictionary> foods, List<String> allergies,
                                                    List<String> preferences, Map<Long, Map<Long, Double>> userItems,
                                                    Map<Long, Double> userVector, boolean collaborative,
                                                    List<Map<String, Object>> adjustments) {
        boolean coldStart = !collaborative;
        List<RecommendationItem> scored = new ArrayList<RecommendationItem>();
        Map<Long, NutritionRuleEngine.DishVerdict> verdicts = new HashMap<Long, NutritionRuleEngine.DishVerdict>();
        for (FoodDictionary food : foods) {
            if (ragService.isAllergenic(food, allergies)) continue;
            double cf = collaborativeScore(food.getId(), user.getId(), userVector, userItems);
            double preference = preferenceScore(food, preferences, user.getFitnessGoal());
            double goal = goalScore(food, user.getFitnessGoal());
            double popularity = popularityScore(food.getId(), userItems);
            double base = cf * 0.50 + preference * 0.25 + goal * 0.15 + popularity * 0.10;
            NutritionRuleEngine.DishVerdict verdict = ragService.judge(food, user.getFitnessGoal());
            verdicts.put(food.getId(), verdict);
            if (!verdict.withinRange()) {
                adjustments.add(downgrade(food, verdict));
            }
            RecommendationItem item = toItem(food, null, base * verdict.getPenalty());
            if (cf > 0) item.setReason("根据相似饮食历史与健康目标推荐");
            else if (preference > 0) item.setReason("根据口味偏好与健身目标推荐");
            else item.setReason("根据营养词典与健身目标推荐");
            scored.add(item);
        }
        if (scored.isEmpty()) throw new BusinessException("没有符合忌口和营养条件的食物");
        scored.sort((left, right) -> Double.compare(right.getScore(), left.getScore()));

        List<Long> used = new ArrayList<Long>();
        Map<String, List<RecommendationItem>> meals = emptyMeals();
        addChoice(meals.get("早餐"), choose(scored, "主食", used), "早餐", used);
        addChoice(meals.get("早餐"), choose(scored, "乳制品", used), "早餐", used);
        addChoice(meals.get("早餐"), choose(scored, "水果", used), "早餐", used);
        addChoice(meals.get("午餐"), choose(scored, "主食", used), "午餐", used);
        addChoice(meals.get("午餐"), choose(scored, "蛋白质", used), "午餐", used);
        addChoice(meals.get("午餐"), choose(scored, "蔬菜", used), "午餐", used);
        addChoice(meals.get("晚餐"), choose(scored, "主食", used), "晚餐", used);
        addChoice(meals.get("晚餐"), choose(scored, "蛋白质", used), "晚餐", used);
        addChoice(meals.get("晚餐"), choose(scored, "蔬菜", used), "晚餐", used);
        addChoice(meals.get("加餐"), choose(scored, "水果", used), "加餐", used);
        addChoice(meals.get("加餐"), choose(scored, "乳制品", used), "加餐", used);
        applyReplacements(scored, meals, used, verdicts, adjustments, user.getFitnessGoal());
        Map<String, BigDecimal> totals = nutritionTotals(meals);
        double targetCalories = value(target.get("calories"));
        double scale = totals.get("calories").doubleValue() <= 0 ? 1
                : Math.max(0.80, Math.min(2.00, targetCalories / totals.get("calories").doubleValue()));
        for (List<RecommendationItem> items : meals.values()) {
            for (RecommendationItem item : items) {
                item.setQuantity(item.getQuantity().multiply(BigDecimal.valueOf(scale)).setScale(0, RoundingMode.HALF_UP));
                recalculate(item);
            }
        }
        totals = nutritionTotals(meals);
        Map<String, Object> checks = new LinkedHashMap<String, Object>();
        checks.put("caloriesWithin20Percent", Math.abs(totals.get("calories").doubleValue() - targetCalories) <= targetCalories * 0.20);
        checks.put("proteinSufficient", totals.get("protein").doubleValue() >= value(target.get("protein")) * 0.80);
        checks.put("fatWithinRange", totals.get("fat").doubleValue() <= value(target.get("fat")) * 1.25);
        checks.put("mealDiversity", used.size() >= 7);
        checks.put("allergyFiltered", true);
        return planResult(user, date, target, coldStart, totals, meals, emptyDishes(), checks,
                collaborative ? "协同过滤 + 营养规则引擎" : "偏好与营养规则（无有效协同邻居）");
    }
    private void addChoice(List<RecommendationItem> meal, RecommendationItem item, String mealType, List<Long> used) {
        if (item == null) return;
        item.setMealType(mealType);
        setDefaultQuantity(item);
        used.add(item.getFoodId());
        meal.add(item);
    }

    private void setDefaultQuantity(RecommendationItem item) {
        if ("主食".equals(item.getCategory())) item.setQuantity(new BigDecimal("150"));
        else if ("蛋白质".equals(item.getCategory())) item.setQuantity(new BigDecimal("120"));
        else if ("蔬菜".equals(item.getCategory())) item.setQuantity(new BigDecimal("200"));
        else if ("水果".equals(item.getCategory())) item.setQuantity(new BigDecimal("150"));
        else if ("乳制品".equals(item.getCategory())) item.setQuantity(new BigDecimal("200"));
        else if ("坚果".equals(item.getCategory())) item.setQuantity(new BigDecimal("20"));
        else item.setQuantity(new BigDecimal("100"));
        recalculate(item);
    }

    private void recalculate(RecommendationItem item) {
        BigDecimal ratio = item.getQuantity().divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP);
        FoodDictionary food = foodMapper.selectById(item.getFoodId());
        item.setCalories(food.getCalories().multiply(ratio).setScale(2, RoundingMode.HALF_UP));
        item.setProtein(food.getProtein().multiply(ratio).setScale(2, RoundingMode.HALF_UP));
        item.setFat(food.getFat().multiply(ratio).setScale(2, RoundingMode.HALF_UP));
        item.setCarbs(food.getCarbs().multiply(ratio).setScale(2, RoundingMode.HALF_UP));
    }

    private Map<String, BigDecimal> nutritionTotals(Map<String, List<RecommendationItem>> meals) {
        BigDecimal calories = BigDecimal.ZERO;
        BigDecimal protein = BigDecimal.ZERO;
        BigDecimal fat = BigDecimal.ZERO;
        BigDecimal carbs = BigDecimal.ZERO;
        for (List<RecommendationItem> meal : meals.values()) {
            for (RecommendationItem item : meal) {
                calories = calories.add(item.getCalories());
                protein = protein.add(item.getProtein());
                fat = fat.add(item.getFat());
                carbs = carbs.add(item.getCarbs());
            }
        }
        Map<String, BigDecimal> totals = new LinkedHashMap<String, BigDecimal>();
        totals.put("calories", calories);
        totals.put("protein", protein);
        totals.put("fat", fat);
        totals.put("carbs", carbs);
        return totals;
    }

    private double collaborativeScore(Long foodId, Long userId, Map<Long, Double> userVector,
                                      Map<Long, Map<Long, Double>> userItems) {
        if (userVector.isEmpty()) return 0;
        double numerator = 0;
        double denominator = 0;
        for (Map.Entry<Long, Map<Long, Double>> entry : userItems.entrySet()) {
            if (entry.getKey().equals(userId) || !entry.getValue().containsKey(foodId)) continue;
            double similarity = cosine(userVector, entry.getValue());
            numerator += similarity * entry.getValue().get(foodId);
            denominator += Math.abs(similarity);
        }
        return denominator == 0 ? 0 : numerator / denominator;
    }

    public static double cosine(Map<Long, Double> left, Map<Long, Double> right) {
        double dot = 0;
        double leftNorm = 0;
        double rightNorm = 0;
        for (Map.Entry<Long, Double> entry : left.entrySet()) {
            leftNorm += entry.getValue() * entry.getValue();
            if (right.containsKey(entry.getKey())) dot += entry.getValue() * right.get(entry.getKey());
        }
        for (Double value : right.values()) rightNorm += value * value;
        if (leftNorm == 0 || rightNorm == 0) return 0;
        return dot / (Math.sqrt(leftNorm) * Math.sqrt(rightNorm));
    }

    private boolean hasCollaborativeSignal(Long userId, Map<Long, Double> userVector,
                                           Map<Long, Map<Long, Double>> userItems) {
        if (userVector.isEmpty()) return false;
        for (Map.Entry<Long, Map<Long, Double>> entry : userItems.entrySet()) {
            if (entry.getKey().equals(userId) || entry.getValue().isEmpty()) continue;
            if (cosine(userVector, entry.getValue()) > 0) return true;
        }
        return false;
    }

    private double preferenceScore(FoodDictionary food, List<String> preferences, String goal) {
        if (preferences.isEmpty()) return 0;
        double score = 0;
        for (String preference : preferences) {
            if (contains(food.getCategory(), preference) || contains(food.getCuisine(), preference)
                    || contains(food.getTaste(), preference)) score += 1;
            if (contains(preference, goal)) score += 0.5;
        }
        return Math.min(1, score / Math.max(1, preferences.size()));
    }

    private double goalScore(FoodDictionary food, String goal) {
        return JsonUtils.toStringList(food.getSuitableGoals(), new ArrayList<String>()).contains(goal) ? 1 : 0.2;
    }

    private double popularityScore(Long foodId, Map<Long, Map<Long, Double>> userItems) {
        double total = 0;
        for (Map<Long, Double> vector : userItems.values()) {
            if (vector.containsKey(foodId)) total += vector.get(foodId);
        }
        return Math.min(1, total / 1000.0);
    }

    private boolean contains(String value, String keyword) {
        return value != null && keyword != null && value.contains(keyword);
    }

    private RecommendationItem toItem(FoodDictionary food, String mealType, double score) {
        RecommendationItem item = new RecommendationItem();
        item.setFoodId(food.getId());
        item.setFoodName(food.getName());
        item.setCategory(food.getCategory());
        item.setMealType(mealType);
        item.setScore(BigDecimal.valueOf(score).setScale(4, RoundingMode.HALF_UP).doubleValue());
        return item;
    }

    private RecommendationItem copyItem(RecommendationItem source) {
        RecommendationItem item = new RecommendationItem();
        item.setFoodId(source.getFoodId());
        item.setFoodName(source.getFoodName());
        item.setCategory(source.getCategory());
        item.setMealType(source.getMealType());
        item.setQuantity(source.getQuantity());
        item.setCalories(source.getCalories());
        item.setProtein(source.getProtein());
        item.setFat(source.getFat());
        item.setCarbs(source.getCarbs());
        item.setScore(source.getScore());
        item.setReason(source.getReason());
        return item;
    }

    private void applyReplacements(List<RecommendationItem> scored, Map<String, List<RecommendationItem>> meals,
                                   List<Long> used, Map<Long, NutritionRuleEngine.DishVerdict> verdicts,
                                   List<Map<String, Object>> adjustments, String goal) {
        for (List<RecommendationItem> items : meals.values()) {
            for (int index = 0; index < items.size(); index++) {
                RecommendationItem current = items.get(index);
                NutritionRuleEngine.DishVerdict verdict = verdicts.get(current.getFoodId());
                if (verdict == null || verdict.withinRange()) continue;
                RecommendationItem alternative = findWithinRange(scored, current.getCategory(), used, verdicts);
                if (alternative == null) continue;
                RecommendationItem replacement = copyItem(alternative);
                replacement.setMealType(current.getMealType());
                setDefaultQuantity(replacement);
                used.remove(current.getFoodId());
                used.add(replacement.getFoodId());
                items.set(index, replacement);
                adjustments.add(replacementRecord(current, replacement, verdict));
            }
        }
    }

    private RecommendationItem findWithinRange(List<RecommendationItem> scored, String category, List<Long> used,
                                               Map<Long, NutritionRuleEngine.DishVerdict> verdicts) {
        for (RecommendationItem candidate : scored) {
            if (used.contains(candidate.getFoodId())) continue;
            if (category == null || !category.equals(candidate.getCategory())) continue;
            NutritionRuleEngine.DishVerdict verdict = verdicts.get(candidate.getFoodId());
            if (verdict != null && verdict.withinRange()) return candidate;
        }
        return null;
    }

    private Map<String, Object> downgrade(FoodDictionary food, NutritionRuleEngine.DishVerdict verdict) {
        Map<String, Object> record = new LinkedHashMap<String, Object>();
        record.put("foodName", food.getName());
        record.put("category", food.getCategory());
        record.put("action", "降权");
        record.put("factor", verdict.getPenalty());
        record.put("rules", ruleMaps(verdict));
        record.put("reason", reasonOf(verdict));
        return record;
    }

    private Map<String, Object> replacementRecord(RecommendationItem current, RecommendationItem replacement,
                                                  NutritionRuleEngine.DishVerdict verdict) {
        Map<String, Object> record = new LinkedHashMap<String, Object>();
        record.put("foodName", current.getFoodName());
        record.put("category", current.getCategory());
        record.put("action", "替换");
        record.put("replacedBy", replacement.getFoodName());
        record.put("factor", verdict.getPenalty());
        record.put("rules", ruleMaps(verdict));
        record.put("reason", reasonOf(verdict) + "；已在同类候选中替换为落在推荐区间内的菜品");
        return record;
    }

    private List<Map<String, Object>> ruleMaps(NutritionRuleEngine.DishVerdict verdict) {
        List<Map<String, Object>> rules = new ArrayList<Map<String, Object>>();
        for (NutritionRuleEngine.RuleHit hit : verdict.getHits()) {
            rules.add(hit.toMap());
        }
        return rules;
    }

    private String reasonOf(NutritionRuleEngine.DishVerdict verdict) {
        if (verdict.getHits().isEmpty()) return "落在推荐区间内";
        NutritionRuleEngine.RuleHit hit = verdict.getHits().get(0);
        return hit.getRule().getTitle() + " 实测"
                + BigDecimal.valueOf(hit.getValue()).setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
                + hit.getRule().getUnit() + "，" + hit.getDirection() + "（" + hit.getRule().getSource() + "）";
    }

    private Map<String, BigDecimal> groupGrams(Map<String, List<RecommendationItem>> meals) {
        Map<String, BigDecimal> grams = new LinkedHashMap<String, BigDecimal>();
        for (List<RecommendationItem> items : meals.values()) {
            for (RecommendationItem item : items) {
                String group = groupOf(item.getCategory(), item.getFoodName());
                if (group == null || item.getQuantity() == null) continue;
                BigDecimal current = grams.get(group);
                grams.put(group, current == null ? item.getQuantity() : current.add(item.getQuantity()));
            }
        }
        return grams;
    }

    private String groupOf(FoodDictionary food) {
        return food == null ? null : groupOf(food.getCategory(), food.getName());
    }

    private String groupOf(String category, String foodName) {
        if (category == null) return null;
        if ("主食".equals(category)) return "谷类";
        if ("蔬菜".equals(category)) return "蔬菜";
        if ("水果".equals(category)) return "水果";
        if ("乳制品".equals(category)) return "奶类";
        if ("坚果".equals(category)) return "大豆坚果";
        if ("豆制品".equals(category)) return "大豆坚果";
        if ("油脂".equals(category)) return "烹调油";
        if ("蛋白质".equals(category)) {
            return foodName != null && (foodName.contains("豆腐") || foodName.contains("豆浆")
                    || foodName.contains("豆干") || foodName.contains("豆皮")
                    || foodName.contains("黄豆") || foodName.contains("大豆"))
                    ? "大豆坚果" : "动物性食物";
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private Map<String, List<RecommendationItem>> mealsOf(Map<String, Object> plan) {
        return (Map<String, List<RecommendationItem>>) plan.get("meals");
    }

    @SuppressWarnings("unchecked")
    private Map<String, List<PlannedDish>> dishesOf(Map<String, Object> plan) {
        return (Map<String, List<PlannedDish>>) plan.get("dishes");
    }

    @SuppressWarnings("unchecked")
    private Map<String, BigDecimal> totalsOf(Map<String, Object> plan) {
        return (Map<String, BigDecimal>) plan.get("totals");
    }

    public Map<String, Object> recoveryAnalysis(Long userId, int days) {
        int range = Math.max(1, Math.min(30, days));
        LocalDate end = LocalDate.now();
        LocalDate start = end.minusDays(range - 1L);
        List<DietRecord> dietRecords = dietRecordMapper.selectList(new LambdaQueryWrapper<DietRecord>()
                .eq(DietRecord::getUserId, userId).ge(DietRecord::getRecordDate, start).le(DietRecord::getRecordDate, end));
        List<FitnessRecord> fitnessRecords = fitnessRecordMapper.selectList(new LambdaQueryWrapper<FitnessRecord>()
                .eq(FitnessRecord::getUserId, userId).ge(FitnessRecord::getRecordDate, start).le(FitnessRecord::getRecordDate, end));
        List<String> dates = new ArrayList<String>();
        List<Double> nutrition = new ArrayList<Double>();
        List<Double> sleep = new ArrayList<Double>();
        List<Double> fatigue = new ArrayList<Double>();
        List<Double> sleepFatigueLeft = new ArrayList<Double>();
        List<Double> sleepFatigueRight = new ArrayList<Double>();
        List<Double> nutritionFatigueLeft = new ArrayList<Double>();
        List<Double> nutritionFatigueRight = new ArrayList<Double>();
        List<Double> sleepNutritionLeft = new ArrayList<Double>();
        List<Double> sleepNutritionRight = new ArrayList<Double>();
        for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
            double calories = 0;
            double sleepHours = 0;
            double fatigueValue = 0;
            int sleepCount = 0;
            int fitnessCount = 0;
            for (DietRecord record : dietRecords) {
                if (date.equals(record.getRecordDate())) calories += record.getCalories().doubleValue();
            }
            for (FitnessRecord record : fitnessRecords) {
                if (date.equals(record.getRecordDate())) {
                    if (record.getSleepHours() != null) { sleepHours += record.getSleepHours().doubleValue(); sleepCount++; }
                    fatigueValue += (record.getRpe() + record.getMuscleSoreness()) / 2.0;
                    fitnessCount++;
                }
            }
            double avgSleep = sleepCount == 0 ? 0 : sleepHours / sleepCount;
            double avgFatigue = fitnessCount == 0 ? 0 : fatigueValue / fitnessCount;
            dates.add(date.toString());
            nutrition.add(calories);
            sleep.add(avgSleep);
            fatigue.add(avgFatigue);
            if (sleepCount > 0 && fitnessCount > 0) {
                sleepFatigueLeft.add(avgSleep);
                sleepFatigueRight.add(avgFatigue);
            }
            if (calories > 0 && fitnessCount > 0) {
                nutritionFatigueLeft.add(calories);
                nutritionFatigueRight.add(avgFatigue);
            }
            if (sleepCount > 0 && calories > 0) {
                sleepNutritionLeft.add(avgSleep);
                sleepNutritionRight.add(calories);
            }
        }
        Map<String, Object> correlations = new LinkedHashMap<String, Object>();
        correlations.put("sleepAndFatigue", pearson(sleepFatigueLeft, sleepFatigueRight));
        correlations.put("nutritionAndFatigue", pearson(nutritionFatigueLeft, nutritionFatigueRight));
        correlations.put("sleepAndNutrition", pearson(sleepNutritionLeft, sleepNutritionRight));
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("dates", dates);
        result.put("nutritionCalories", nutrition);
        result.put("sleepHours", sleep);
        result.put("fatigueScore", fatigue);
        result.put("correlations", correlations);
        return result;
    }

    public Map<String, Object> plateau(Long userId) {
        User user = requireUser(userId);
        List<Map<String, Object>> history = JsonUtils.read(user.getBodyMetricHistory(),
                new TypeReference<List<Map<String, Object>>>() { }, new ArrayList<Map<String, Object>>());
        LocalDate cutoff = LocalDate.now().minusDays(13);
        Map<LocalDate, Double> weightsByDate = new LinkedHashMap<LocalDate, Double>();
        Map<LocalDate, Double> bodyFatsByDate = new LinkedHashMap<LocalDate, Double>();
        for (Map<String, Object> metric : history) {
            try {
                LocalDate date = LocalDate.parse(String.valueOf(metric.get("date")));
                if (date.isBefore(cutoff)) continue;
                Double weight = number(metric.get("weight"));
                Double bodyFat = number(metric.get("bodyFat"));
                if (weight != null && weight > 0) weightsByDate.put(date, weight);
                if (bodyFat != null && bodyFat > 0) bodyFatsByDate.put(date, bodyFat);
            } catch (Exception ignored) {
            }
        }
        List<Double> weights = new ArrayList<Double>(weightsByDate.values());
        List<Double> bodyFats = new ArrayList<Double>(bodyFatsByDate.values());
        boolean weightPlateau = weights.size() >= 2 && spanDays(weightsByDate) >= 13 && range(weights) < 0.3;
        boolean bodyFatPlateau = bodyFats.size() >= 2 && spanDays(bodyFatsByDate) >= 13 && range(bodyFats) < 0.3;
        boolean triggered = weightPlateau || bodyFatPlateau;
        List<String> suggestions = new ArrayList<String>();
        if (triggered) {
            suggestions.add("可结合训练日情况对碳水摄入进行小幅调整，并继续记录体重和体脂。");
            suggestions.add("可改变运动强度或训练方式，同时保留至少1个主动恢复日。");
        } else {
            suggestions.add("当前身体指标仍在变化或数据不足，继续按计划记录。");
        }
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("triggered", triggered);
        result.put("weightPlateau", weightPlateau);
        result.put("bodyFatPlateau", bodyFatPlateau);
        result.put("periodDays", 14);
        result.put("weightRange", weights.size() >= 2 ? range(weights) : null);
        result.put("bodyFatRange", bodyFats.size() >= 2 ? range(bodyFats) : null);
        result.put("suggestions", suggestions);
        return result;
    }

    private Double pearson(List<Double> left, List<Double> right) {
        if (left.size() < 2 || left.size() != right.size()) return null;
        double leftMean = 0;
        double rightMean = 0;
        for (int i = 0; i < left.size(); i++) { leftMean += left.get(i); rightMean += right.get(i); }
        leftMean /= left.size();
        rightMean /= right.size();
        double numerator = 0;
        double leftVariance = 0;
        double rightVariance = 0;
        for (int i = 0; i < left.size(); i++) {
            double l = left.get(i) - leftMean;
            double r = right.get(i) - rightMean;
            numerator += l * r;
            leftVariance += l * l;
            rightVariance += r * r;
        }
        if (leftVariance == 0 || rightVariance == 0) return 0.0;
        return numerator / Math.sqrt(leftVariance * rightVariance);
    }

    private Double number(Object value) {
        if (value == null) return null;
        try { return Double.valueOf(String.valueOf(value)); } catch (Exception exception) { return null; }
    }

    private double range(List<Double> values) {
        double min = values.get(0);
        double max = values.get(0);
        for (Double value : values) { min = Math.min(min, value); max = Math.max(max, value); }
        return max - min;
    }

    private int spanDays(Map<LocalDate, Double> values) {
        if (values.size() < 2) return 0;
        List<LocalDate> dates = new ArrayList<LocalDate>(values.keySet());
        dates.sort(LocalDate::compareTo);
        return (int) java.time.temporal.ChronoUnit.DAYS.between(dates.get(0), dates.get(dates.size() - 1));
    }

    private User requireUser(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) throw new BusinessException(404, "用户不存在");
        return user;
    }
}


