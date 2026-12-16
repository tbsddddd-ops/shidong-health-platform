package com.gzgs.health.recommendation.rag;

import com.gzgs.health.diet.entity.FoodDictionary;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 菜品级方案中的落位菜品：引用菜谱库里的菜品，并携带餐次、得分、降权系数、推荐依据
 * 与本份量的食材克数。营养合计由食材克数与食物字典实时重算，不使用菜谱基准值。
 */
public class PlannedDish {
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final Recipe recipe;
    private String mealType;
    private double score;
    private double penalty = 1.0;
    private String reason;
    private final List<Ingredient> ingredients = new ArrayList<Ingredient>();
    private BigDecimal calories = BigDecimal.ZERO;
    private BigDecimal protein = BigDecimal.ZERO;
    private BigDecimal fat = BigDecimal.ZERO;
    private BigDecimal carbs = BigDecimal.ZERO;
    private BigDecimal fiber = BigDecimal.ZERO;

    public PlannedDish(Recipe recipe) {
        this.recipe = recipe;
    }

    /** 仅供内部使用，不作为响应字段输出 */
    public Recipe recipe() {
        return recipe;
    }

    public String getDishName() {
        return recipe.getName();
    }

    public String getDishType() {
        return recipe.getDishType();
    }

    public String getCuisine() {
        return recipe.getCuisine();
    }

    public String getTaste() {
        return recipe.getTaste();
    }

    public String getMealType() {
        return mealType;
    }

    public void setMealType(String mealType) {
        this.mealType = mealType;
    }

    public double getScore() {
        return score;
    }

    public void setScore(double score) {
        this.score = score;
    }

    public double getPenalty() {
        return penalty;
    }

    public void setPenalty(double penalty) {
        this.penalty = penalty;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public List<Ingredient> getIngredients() {
        return ingredients;
    }

    public BigDecimal getCalories() {
        return calories;
    }

    public BigDecimal getProtein() {
        return protein;
    }

    public BigDecimal getFat() {
        return fat;
    }

    public BigDecimal getCarbs() {
        return carbs;
    }

    public BigDecimal getFiber() {
        return fiber;
    }

    /** 按当前食材克数重算本份量营养合计 */
    public void recalculate(Map<Long, FoodDictionary> foodById) {
        BigDecimal totalCalories = BigDecimal.ZERO;
        BigDecimal totalProtein = BigDecimal.ZERO;
        BigDecimal totalFat = BigDecimal.ZERO;
        BigDecimal totalCarbs = BigDecimal.ZERO;
        BigDecimal totalFiber = BigDecimal.ZERO;
        for (Ingredient ingredient : ingredients) {
            FoodDictionary food = foodById.get(ingredient.foodId());
            if (food == null) {
                continue;
            }
            BigDecimal ratio = ingredient.getGrams().divide(HUNDRED, 6, RoundingMode.HALF_UP);
            totalCalories = totalCalories.add(scale(food.getCalories(), ratio));
            totalProtein = totalProtein.add(scale(food.getProtein(), ratio));
            totalFat = totalFat.add(scale(food.getFat(), ratio));
            totalCarbs = totalCarbs.add(scale(food.getCarbs(), ratio));
            totalFiber = totalFiber.add(scale(food.getFiber(), ratio));
        }
        this.calories = round(totalCalories);
        this.protein = round(totalProtein);
        this.fat = round(totalFat);
        this.carbs = round(totalCarbs);
        this.fiber = round(totalFiber);
    }

    private static BigDecimal scale(BigDecimal value, BigDecimal ratio) {
        return value == null ? BigDecimal.ZERO : value.multiply(ratio);
    }

    private static BigDecimal round(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    /** 本份量的一种食材：食材名 + 克数，并保留菜谱基准克数供用量下限判断 */
    public static class Ingredient {
        private final Long foodId;
        private final String foodName;
        private final BigDecimal baseGrams;
        private BigDecimal grams;

        public Ingredient(Long foodId, String foodName, BigDecimal baseGrams, BigDecimal grams) {
            this.foodId = foodId;
            this.foodName = foodName;
            this.baseGrams = baseGrams;
            this.grams = grams;
        }

        /** 仅供内部使用，不作为响应字段输出 */
        public Long foodId() {
            return foodId;
        }

        /** 仅供内部使用，不作为响应字段输出 */
        public BigDecimal baseGrams() {
            return baseGrams;
        }

        public String getFoodName() {
            return foodName;
        }

        public BigDecimal getGrams() {
            return grams;
        }

        public void setGrams(BigDecimal grams) {
            this.grams = grams;
        }
    }
}
