package com.gzgs.health.recommendation.rag;

import com.gzgs.health.diet.entity.FoodDictionary;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeLibraryTest {

    @Test
    void shouldResolveIngredientsAndComputeBaseNutrition() {
        RecipeLibrary library = RecipeLibrary.load(Arrays.asList(
                food(1L, "番茄", "蔬菜", 15, 0.9, 0.2, 3.3, 0.5),
                food(2L, "鸡蛋", "蛋白质", 144, 13.3, 8.8, 2.8, 0),
                food(3L, "豆油", "油脂", 899, 0, 99.9, 0, 0)));

        Recipe dish = find(library, "西红柿炒蛋");
        assertNotNull(dish, "菜谱库应包含西红柿炒蛋");
        assertEquals("荤菜", dish.getDishType());
        assertTrue(dish.getMealSlots().contains("午餐"));
        assertEquals(3, dish.getIngredients().size());
        // 配方克数原样保留，供最终输出“每种食材多少克”
        assertEquals(200.0, grams(dish, "番茄"), 0.01);
        assertEquals(100.0, grams(dish, "鸡蛋"), 0.01);
        assertEquals(8.0, grams(dish, "豆油"), 0.01);
        // 基准营养 = 食材按克数合计：番茄30 + 鸡蛋144 + 豆油71.92
        assertEquals(245.92, dish.getCalories(), 0.05);
        assertEquals(15.1, dish.getProtein(), 0.05);
    }

    @Test
    void shouldFallBackToBaseNameWhenExactNameMissing() {
        RecipeLibrary library = RecipeLibrary.load(Arrays.asList(
                food(1L, "番茄", "蔬菜", 15, 0.9, 0.2, 3.3, 0.5),
                food(2L, "鸡蛋（白皮）", "蛋白质", 144, 13.3, 8.8, 2.8, 0),
                food(3L, "豆油", "油脂", 899, 0, 99.9, 0, 0)));

        Recipe dish = find(library, "西红柿炒蛋");
        assertNotNull(dish, "鸡蛋未精确匹配时应按基名解析到 鸡蛋（白皮）");
        assertTrue(dish.getIngredients().stream().anyMatch((i) -> "鸡蛋（白皮）".equals(i.getFoodName())));
    }

    @Test
    void shouldReportUnresolvedIngredientsWithoutFailing() {
        RecipeLibrary library = RecipeLibrary.load(Arrays.asList(
                food(1L, "番茄", "蔬菜", 15, 0.9, 0.2, 3.3, 0.5)));

        assertFalse(library.unresolvedIngredients().isEmpty(), "缺失食材应被记录");
        assertTrue(library.unresolvedIngredients().stream()
                .anyMatch((item) -> item.startsWith("西红柿炒蛋 -> ")));
        // 食材不全的菜品被整体跳过，不影响其他菜品
        for (Recipe recipe : library.recipes()) {
            assertEquals("番茄", recipe.getIngredients().get(0).getFoodName().split("（")[0]);
        }
    }

    @Test
    void shouldReturnEmptyLibraryWhenNoIngredientResolves() {
        RecipeLibrary library = RecipeLibrary.load(new ArrayList<FoodDictionary>());
        assertTrue(library.recipes().isEmpty());
        assertFalse(library.unresolvedIngredients().isEmpty());
    }

    private Recipe find(RecipeLibrary library, String name) {
        for (Recipe recipe : library.recipes()) {
            if (name.equals(recipe.getName())) {
                return recipe;
            }
        }
        return null;
    }

    private double grams(Recipe recipe, String foodName) {
        for (Recipe.Ingredient ingredient : recipe.getIngredients()) {
            if (foodName.equals(ingredient.getFoodName())) {
                return ingredient.getGrams().doubleValue();
            }
        }
        return -1;
    }

    private FoodDictionary food(Long id, String name, String category, double calories, double protein,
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
