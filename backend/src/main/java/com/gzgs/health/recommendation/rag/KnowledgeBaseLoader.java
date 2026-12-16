package com.gzgs.health.recommendation.rag;

import com.gzgs.health.common.BusinessException;
import com.gzgs.health.diet.entity.FoodDictionary;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 菜品营养知识库加载与切分。知识库在应用内构建，不引入外部向量库或分布式中间件。
 */
@Component
public class KnowledgeBaseLoader {
    private static final String RESOURCE = "knowledge/nutrition_knowledge.txt";
    private static final int MAX_CHUNK_CHARS = 160;

    public List<KnowledgeChunk> load(List<FoodDictionary> foods) {
        List<KnowledgeChunk> chunks = new ArrayList<KnowledgeChunk>();
        chunks.addAll(chunkBlocks(parseBlocks(readResource())));
        if (foods != null) {
            for (FoodDictionary food : foods) {
                chunks.add(toDishChunk(food));
            }
        }
        if (chunks.isEmpty()) {
            throw new BusinessException("菜品营养知识库为空，无法建立检索索引");
        }
        return chunks;
    }

    /** 把菜谱转为知识块，使其进入菜品营养知识库并可被检索引用 */
    public static KnowledgeChunk toRecipeChunk(Recipe recipe) {
        KnowledgeChunk chunk = new KnowledgeChunk();
        chunk.setId("RECIPE-" + recipe.getName());
        chunk.setType("recipe");
        chunk.setCode("RECIPE-" + recipe.getName());
        chunk.setTitle(recipe.getName());
        chunk.setSource("本项目菜谱库（食材营养口径同《中国食物成分表标准版(第6版)》）");
        chunk.setCategory(recipe.getDishType());
        chunk.setCuisine(recipe.getCuisine());
        chunk.setTaste(recipe.getTaste());
        chunk.setCalories(recipe.getCalories());
        chunk.setProtein(recipe.getProtein());
        chunk.setFat(recipe.getFat());
        chunk.setCarbs(recipe.getCarbs());
        chunk.setFiber(recipe.getFiber());
        chunk.setUnit("1份");
        chunk.setText(describeRecipe(recipe));
        return chunk;
    }

    private static String describeRecipe(Recipe recipe) {
        StringBuilder builder = new StringBuilder();
        builder.append("菜品：").append(recipe.getName());
        builder.append("，类型：").append(recipe.getDishType());
        builder.append("，菜系：").append(recipe.getCuisine());
        builder.append("，口味：").append(recipe.getTaste());
        builder.append("，适用餐次：").append(String.join("、", recipe.getMealSlots()));
        builder.append("。配方（1份）：");
        for (int index = 0; index < recipe.getIngredients().size(); index++) {
            Recipe.Ingredient ingredient = recipe.getIngredients().get(index);
            if (index > 0) {
                builder.append("、");
            }
            builder.append(ingredient.getFoodName()).append(' ')
                    .append(ingredient.getGrams().stripTrailingZeros().toPlainString()).append('克');
        }
        builder.append("。按该配方合计：热量").append(number(recipe.getCalories())).append("kcal");
        builder.append("，蛋白质").append(number(recipe.getProtein())).append("g");
        builder.append("，脂肪").append(number(recipe.getFat())).append("g");
        builder.append("，碳水化合物").append(number(recipe.getCarbs())).append("g");
        builder.append("，膳食纤维").append(number(recipe.getFiber())).append("g。");
        return builder.toString();
    }

    private static String number(double value) {
        return java.math.BigDecimal.valueOf(value).setScale(1, java.math.RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString();
    }

    public static KnowledgeChunk toDishChunk(FoodDictionary food) {
        KnowledgeChunk chunk = new KnowledgeChunk();
        chunk.setId("DISH-" + food.getId());
        chunk.setType("dish");
        chunk.setCode("DISH-" + food.getId());
        chunk.setFoodId(food.getId());
        chunk.setTitle(food.getName());
        chunk.setSource("中国食物成分表口径（本项目食物字典）");
        chunk.setCategory(food.getCategory());
        chunk.setCuisine(food.getCuisine());
        chunk.setTaste(food.getTaste());
        chunk.setGoals(food.getSuitableGoals());
        chunk.setCalories(number(food.getCalories()));
        chunk.setProtein(number(food.getProtein()));
        chunk.setFat(number(food.getFat()));
        chunk.setCarbs(number(food.getCarbs()));
        chunk.setFiber(number(food.getFiber()));
        chunk.setUnit(food.getUnit());
        chunk.setText(describeDish(food));
        return chunk;
    }

    private static String describeDish(FoodDictionary food) {
        StringBuilder builder = new StringBuilder();
        builder.append("菜品与食材：").append(food.getName());
        if (food.getCategory() != null) builder.append("，类别：").append(food.getCategory());
        if (food.getCuisine() != null) builder.append("，菜系：").append(food.getCuisine());
        if (food.getTaste() != null) builder.append("，口味：").append(food.getTaste());
        builder.append("。适宜健身目标：").append(food.getSuitableGoals());
        builder.append("。营养数值按").append(food.getUnit() == null ? "100克" : food.getUnit()).append("计：");
        builder.append("热量").append(text(food.getCalories())).append("kcal");
        builder.append("，蛋白质").append(text(food.getProtein())).append("g");
        builder.append("，脂肪").append(text(food.getFat())).append("g");
        builder.append("，碳水化合物").append(text(food.getCarbs())).append("g");
        builder.append("，膳食纤维").append(text(food.getFiber())).append("g。");
        return builder.toString();
    }

    private String readResource() {
        ClassPathResource resource = new ClassPathResource(RESOURCE);
        if (!resource.exists()) {
            throw new BusinessException("知识库资料缺失：" + RESOURCE);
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
            throw new BusinessException("知识库资料读取失败：" + exception.getMessage());
        }
        return builder.toString();
    }

    private List<Map<String, String>> parseBlocks(String content) {
        List<Map<String, String>> blocks = new ArrayList<Map<String, String>>();
        Map<String, String> current = new LinkedHashMap<String, String>();
        String lastKey = null;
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
                lastKey = null;
                continue;
            }
            int separator = line.indexOf(':');
            if (separator > 0 && isKey(line.substring(0, separator))) {
                lastKey = line.substring(0, separator).trim();
                current.put(lastKey, unquote(line.substring(separator + 1).trim()));
            } else if (lastKey != null) {
                current.put(lastKey, current.get(lastKey) + line);
            }
        }
        if (!current.isEmpty()) {
            blocks.add(current);
        }
        return blocks;
    }

    private boolean isKey(String candidate) {
        String key = candidate.trim();
        if (key.isEmpty() || key.length() > 12) {
            return false;
        }
        for (int index = 0; index < key.length(); index++) {
            char character = key.charAt(index);
            if (character != '_' && !Character.isLetterOrDigit(character)) {
                return false;
            }
        }
        return true;
    }

    private static String unquote(String value) {
        if (value.length() >= 2) {
            char first = value.charAt(0);
            if ((first == '\'' || first == '"') && value.charAt(value.length() - 1) == first) {
                return value.substring(1, value.length() - 1).trim();
            }
        }
        return value;
    }

    private List<KnowledgeChunk> chunkBlocks(List<Map<String, String>> blocks) {
        List<KnowledgeChunk> chunks = new ArrayList<KnowledgeChunk>();
        for (Map<String, String> block : blocks) {
            String text = block.get("text");
            if (text == null || text.trim().isEmpty()) {
                continue;
            }
            List<String> parts = split(text);
            for (int index = 0; index < parts.size(); index++) {
                KnowledgeChunk chunk = new KnowledgeChunk();
                String code = block.get("code");
                chunk.setId(code + "#" + (index + 1));
                chunk.setCode(code);
                chunk.setType(block.get("type"));
                chunk.setTitle(parts.size() == 1 ? block.get("title") : block.get("title") + "（第" + (index + 1) + "段）");
                chunk.setSource(block.get("source"));
                chunk.setText(parts.get(index));
                chunk.setMin(decimal(block.get("min")));
                chunk.setMax(decimal(block.get("max")));
                chunk.setUnit(block.get("unit"));
                chunk.setTarget(block.get("target"));
                chunk.setGroup(block.get("group"));
                chunks.add(chunk);
            }
        }
        return chunks;
    }

    private List<String> split(String text) {
        List<String> sentences = new ArrayList<String>();
        StringBuilder current = new StringBuilder();
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            current.append(character);
            if (character == '\u3002' || character == '\uff1b' || character == ';'
                    || character == '\uff01' || character == '!' || character == '\uff1f' || character == '?') {
                sentences.add(current.toString());
                current.setLength(0);
            }
        }
        if (current.length() > 0) {
            sentences.add(current.toString());
        }
        List<String> parts = new ArrayList<String>();
        StringBuilder buffer = new StringBuilder();
        for (String sentence : sentences) {
            if (buffer.length() > 0 && buffer.length() + sentence.length() > MAX_CHUNK_CHARS) {
                parts.add(buffer.toString());
                buffer.setLength(0);
            }
            buffer.append(sentence);
        }
        if (buffer.length() > 0) {
            parts.add(buffer.toString());
        }
        return parts;
    }

    private static Double decimal(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        try {
            return Double.valueOf(value.trim());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static Double number(java.math.BigDecimal value) {
        return value == null ? null : Double.valueOf(value.doubleValue());
    }

    private static String text(java.math.BigDecimal value) {
        return value == null ? "0" : value.stripTrailingZeros().toPlainString();
    }
}
