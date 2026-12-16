package com.gzgs.health.recommendation.rag;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 菜谱（复合菜品）。基准配方为 1 份，营养值由食材按克数实时合计。
 * 推荐链路的最终输出是菜谱，而不是单个食材。
 */
public class Recipe {
    private String name;
    private String dishType;
    private String cuisine;
    private String taste;
    private List<String> mealSlots = new ArrayList<String>();
    private List<Ingredient> ingredients = new ArrayList<Ingredient>();
    private double calories;
    private double protein;
    private double fat;
    private double carbs;
    private double fiber;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDishType() {
        return dishType;
    }

    public void setDishType(String dishType) {
        this.dishType = dishType;
    }

    public String getCuisine() {
        return cuisine;
    }

    public void setCuisine(String cuisine) {
        this.cuisine = cuisine;
    }

    public String getTaste() {
        return taste;
    }

    public void setTaste(String taste) {
        this.taste = taste;
    }

    public List<String> getMealSlots() {
        return mealSlots;
    }

    public List<Ingredient> getIngredients() {
        return ingredients;
    }

    public double getCalories() {
        return calories;
    }

    public double getProtein() {
        return protein;
    }

    public double getFat() {
        return fat;
    }

    public double getCarbs() {
        return carbs;
    }

    public double getFiber() {
        return fiber;
    }

    /** 基准配方合计营养（1 份） */
    public void setNutrition(double calories, double protein, double fat, double carbs, double fiber) {
        this.calories = calories;
        this.protein = protein;
        this.fat = fat;
        this.carbs = carbs;
        this.fiber = fiber;
    }

    public boolean appliesTo(String mealType) {
        return mealSlots.contains(mealType);
    }

    /** 配方的食材清单：食材名 + 克数 */
    public static class Ingredient {
        private final Long foodId;
        private final String foodName;
        private final BigDecimal grams;

        public Ingredient(Long foodId, String foodName, BigDecimal grams) {
            this.foodId = foodId;
            this.foodName = foodName;
            this.grams = grams;
        }

        public Long getFoodId() {
            return foodId;
        }

        public String getFoodName() {
            return foodName;
        }

        public BigDecimal getGrams() {
            return grams;
        }
    }
}
