package com.gzgs.health.recommendation.rag;

import com.gzgs.health.common.BusinessException;
import com.gzgs.health.diet.entity.FoodDictionary;
import org.springframework.core.io.ClassPathResource;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 菜谱库加载与食材解析。菜谱来自 classpath:knowledge/recipe_library.txt，
 * 食材名按“精确匹配优先、其次基名匹配”解析到食物字典条目（如 牛肉 -> 牛肉（后腿））。
 * 基准配方为 1 份，营养值由食材按克数合计，保证与食物字典同源。
 */
public class RecipeLibrary {
    private static final String RESOURCE = "knowledge/recipe_library.txt";

    private final List<Recipe> recipes;
    private final List<String> unresolved;

    private RecipeLibrary(List<Recipe> recipes, List<String> unresolved) {
        this.recipes = recipes;
        this.unresolved = unresolved;
    }

    public List<Recipe> recipes() {
        return recipes;
    }

    public List<String> unresolvedIngredients() {
        return unresolved;
    }

    public static RecipeLibrary load(List<FoodDictionary> foods) {
        Map<Long, FoodDictionary> foodsById = new LinkedHashMap<Long, FoodDictionary>();
        Map<String, FoodDictionary> exact = new LinkedHashMap<String, FoodDictionary>();
        Map<String, FoodDictionary> byBase = new LinkedHashMap<String, FoodDictionary>();
        for (FoodDictionary food : foods) {
            foodsById.put(food.getId(), food);
            if (!exact.containsKey(food.getName())) {
                exact.put(food.getName(), food);
            }
            String base = baseName(food.getName());
            FoodDictionary current = byBase.get(base);
            if (current == null || prefer(food, current)) {
                byBase.put(base, food);
            }
        }

        List<Recipe> recipes = new ArrayList<Recipe>();
        List<String> unresolved = new ArrayList<String>();
        for (Map<String, String> block : parse(readResource())) {
            if (!"recipe".equals(block.get("type"))) {
                continue;
            }
            String name = trim(block.get("name"));
            if (name.isEmpty()) {
                continue;
            }
            Recipe recipe = new Recipe();
            recipe.setName(name);
            recipe.setDishType(trim(block.get("dishType")));
            recipe.setCuisine(trim(block.get("cuisine")));
            recipe.setTaste(trim(block.get("taste")));
            for (String slot : trim(block.get("meal")).split("\\|")) {
                if (!slot.trim().isEmpty()) {
                    recipe.getMealSlots().add(slot.trim());
                }
            }
            boolean resolvable = true;
            for (String entry : trim(block.get("ingredient")).split("\\|")) {
                if (entry.trim().isEmpty()) {
                    continue;
                }
                int index = entry.lastIndexOf(':');
                if (index <= 0) {
                    continue;
                }
                String foodName = entry.substring(0, index).trim();
                BigDecimal grams = decimal(entry.substring(index + 1).trim());
                FoodDictionary food = resolve(foodName, exact, byBase);
                if (food == null || grams == null || grams.doubleValue() <= 0) {
                    unresolved.add(recipe.getName() + " -> " + foodName);
                    resolvable = false;
                    continue;
                }
                recipe.getIngredients().add(new Recipe.Ingredient(food.getId(), food.getName(), grams));
            }
            if (!resolvable || recipe.getIngredients().isEmpty()) {
                continue;
            }
            compute(recipe, foodsById);
            recipes.add(recipe);
        }
        return new RecipeLibrary(recipes, unresolved);
    }

    /** 按克数合计基准配方营养（1 份） */
    private static void compute(Recipe recipe, Map<Long, FoodDictionary> foodsById) {
        double calories = 0;
        double protein = 0;
        double fat = 0;
        double carbs = 0;
        double fiber = 0;
        for (Recipe.Ingredient ingredient : recipe.getIngredients()) {
            FoodDictionary food = foodsById.get(ingredient.getFoodId());
            if (food == null) {
                continue;
            }
            double ratio = ingredient.getGrams().doubleValue() / 100.0;
            calories += value(food.getCalories()) * ratio;
            protein += value(food.getProtein()) * ratio;
            fat += value(food.getFat()) * ratio;
            carbs += value(food.getCarbs()) * ratio;
            fiber += value(food.getFiber()) * ratio;
        }
        recipe.setNutrition(calories, protein, fat, carbs, fiber);
    }

    private static FoodDictionary resolve(String foodName, Map<String, FoodDictionary> exact,
                                         Map<String, FoodDictionary> byBase) {
        FoodDictionary food = exact.get(foodName);
        return food != null ? food : byBase.get(baseName(foodName));
    }

    /** 基名解析优先级：无括号者优先，其次名称更短者 */
    private static boolean prefer(FoodDictionary candidate, FoodDictionary current) {
        boolean candidatePlain = !candidate.getName().contains("（");
        boolean currentPlain = !current.getName().contains("（");
        if (candidatePlain != currentPlain) {
            return candidatePlain;
        }
        return candidate.getName().length() < current.getName().length();
    }

    private static String baseName(String name) {
        if (name == null) {
            return "";
        }
        int index = name.indexOf('（');
        return (index > 0 ? name.substring(0, index) : name).trim();
    }

    /** 解析 `===` 分隔的条目；重复字段（如 ingredient）以 | 拼接 */
    private static List<Map<String, String>> parse(String content) {
        List<Map<String, String>> blocks = new ArrayList<Map<String, String>>();
        Map<String, String> current = new LinkedHashMap<String, String>();
        for (String raw : content.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if ("===".equals(line)) {
                if (!current.isEmpty()) {
                    blocks.add(current);
                }
                current = new LinkedHashMap<String, String>();
                continue;
            }
            int separator = line.indexOf(':');
            if (separator <= 0) {
                continue;
            }
            String key = line.substring(0, separator).trim();
            String value = line.substring(separator + 1).trim();
            String existing = current.get(key);
            current.put(key, existing == null ? value : existing + "|" + value);
        }
        if (!current.isEmpty()) {
            blocks.add(current);
        }
        return blocks;
    }

    private static String readResource() {
        ClassPathResource resource = new ClassPathResource(RESOURCE);
        if (!resource.exists()) {
            throw new BusinessException("菜谱库资料缺失：" + RESOURCE);
        }
        StringBuilder builder = new StringBuilder();
        try (InputStream input = resource.getInputStream();
             BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            String line = reader.readLine();
            if (line != null && line.startsWith("\uFEFF")) {
                line = line.substring(1);
            }
            while (line != null) {
                builder.append(line).append('\n');
                line = reader.readLine();
            }
        } catch (Exception exception) {
            throw new BusinessException("菜谱库资料读取失败：" + exception.getMessage());
        }
        return builder.toString();
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private static BigDecimal decimal(String value) {
        try {
            return new BigDecimal(value);
        } catch (Exception exception) {
            return null;
        }
    }

    private static double value(BigDecimal number) {
        return number == null ? 0 : number.doubleValue();
    }
}
