package com.gzgs.health.recommendation.service;

import com.gzgs.health.diet.entity.FoodDictionary;
import org.springframework.core.io.ClassPathResource;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** 从仓库正式食物种子加载评测夹具，避免用缩减字典制造失真的营养结果。 */
final class GoldFoodFixtures {
    private GoldFoodFixtures() {
    }

    static List<FoodDictionary> load() {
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
        long id = 1000;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new ClassPathResource("db/food-dictionary-seed.sql").getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (!line.startsWith("('")) continue;
                if (line.endsWith(";")) line = line.substring(0, line.length() - 1);
                if (line.endsWith(",")) line = line.substring(0, line.length() - 1);
                List<String> values = values(line.substring(1, line.length() - 1));
                if (values.size() < 14) continue;
                FoodDictionary item = new FoodDictionary();
                item.setId(id++); item.setName(values.get(0)); item.setCategory(values.get(1));
                item.setCuisine(values.get(2)); item.setTaste(values.get(3));
                item.setCalories(decimal(values.get(4))); item.setProtein(decimal(values.get(5)));
                item.setFat(decimal(values.get(6))); item.setCarbs(decimal(values.get(7)));
                item.setFiber(decimal(values.get(8))); item.setUnit(values.get(9));
                item.setSuitableGoals(values.get(10)); item.setIsTemplate(Integer.parseInt(values.get(11)));
                item.setStatus(Integer.parseInt(values.get(13)));
                foods.add(item);
            }
        } catch (Exception exception) {
            throw new IllegalStateException("无法加载食物种子", exception);
        }
        return foods;
    }

    private static List<String> values(String row) {
        List<String> result = new ArrayList<String>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int index = 0; index < row.length(); index++) {
            char value = row.charAt(index);
            if (value == '\'') {
                if (quoted && index + 1 < row.length() && row.charAt(index + 1) == '\'') {
                    current.append('\''); index++;
                } else quoted = !quoted;
            } else if (value == ',' && !quoted) {
                result.add(current.toString()); current.setLength(0);
            } else current.append(value);
        }
        result.add(current.toString());
        for (int index = 0; index < result.size(); index++) result.set(index, result.get(index).trim());
        return result;
    }

    private static FoodDictionary food(Long id, String name, String category, String taste, double calories,
                                       double protein, double fat, double carbs, double fiber) {
        FoodDictionary food = new FoodDictionary();
        food.setId(id); food.setName(name); food.setCategory(category); food.setCuisine("中式");
        food.setTaste(taste); food.setUnit("100克"); food.setSuitableGoals("[\"增肌\",\"减脂\",\"维持\"]");
        food.setCalories(BigDecimal.valueOf(calories)); food.setProtein(BigDecimal.valueOf(protein));
        food.setFat(BigDecimal.valueOf(fat)); food.setCarbs(BigDecimal.valueOf(carbs));
        food.setFiber(BigDecimal.valueOf(fiber)); food.setStatus(1); food.setIsTemplate(0);
        return food;
    }

    private static BigDecimal decimal(String value) {
        try { return new BigDecimal(value); } catch (Exception exception) { return BigDecimal.ZERO; }
    }
}
