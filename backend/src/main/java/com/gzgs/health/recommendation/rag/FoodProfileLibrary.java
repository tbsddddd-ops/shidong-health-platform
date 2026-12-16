package com.gzgs.health.recommendation.rag;

import com.gzgs.health.common.BusinessException;
import com.gzgs.health.diet.entity.FoodDictionary;
import org.springframework.core.io.ClassPathResource;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 微量营养素和结构化过敏原档案，供知识检索和忌口过滤共同使用。 */
public class FoodProfileLibrary {
    private static final String RESOURCE = "knowledge/food_profile.txt";
    private final Map<String, Profile> profiles;

    private FoodProfileLibrary(Map<String, Profile> profiles) {
        this.profiles = profiles;
    }

    public static FoodProfileLibrary load() {
        Map<String, Profile> profiles = new LinkedHashMap<String, Profile>();
        for (Map<String, String> block : parse(readResource())) {
            if (!"food-profile".equals(block.get("type"))) continue;
            String food = trim(block.get("food"));
            if (!food.isEmpty()) profiles.put(food, new Profile(block));
        }
        return new FoodProfileLibrary(profiles);
    }

    public int size() {
        return profiles.size();
    }

    public List<KnowledgeChunk> chunks() {
        List<KnowledgeChunk> chunks = new ArrayList<KnowledgeChunk>();
        for (Profile profile : profiles.values()) chunks.add(profile.toChunk());
        return chunks;
    }

    public boolean isAllergenic(FoodDictionary food, List<String> requested) {
        if (food == null || food.getName() == null || requested == null) return false;
        Profile profile = profiles.get(food.getName());
        List<String> tags = profile == null ? Collections.<String>emptyList() : profile.allergens;
        for (String raw : requested) {
            String allergy = trim(raw);
            if (allergy.isEmpty()) continue;
            if (matchesTag(tags, allergy) || matchesName(food.getName(), allergy)) return true;
        }
        return false;
    }

    private static boolean matchesTag(List<String> tags, String allergy) {
        if (tags.isEmpty()) return false;
        if (containsAny(allergy, "虾", "海鲜", "贝", "蟹")) return tags.contains("甲壳与贝类") || tags.contains("鱼类");
        if (allergy.contains("鱼")) return tags.contains("鱼类");
        if (containsAny(allergy, "牛奶", "奶", "乳")) return tags.contains("乳制品");
        if (allergy.contains("蛋")) return tags.contains("蛋类");
        if (allergy.contains("坚果")) return tags.contains("坚果") || tags.contains("种子类");
        if (allergy.contains("小麦") || allergy.contains("麸质")) return tags.contains("小麦麸质");
        if (allergy.contains("大豆")) return tags.contains("大豆");
        for (String tag : tags) if (tag.contains(allergy) || allergy.contains(tag)) return true;
        return false;
    }

    private static boolean matchesName(String foodName, String allergy) {
        if (foodName.contains(allergy)) return true;
        if (containsAny(allergy, "虾", "海鲜", "贝", "蟹")) return containsAny(foodName, "虾", "蟹", "贝", "蛤", "蚝", "扇贝");
        if (allergy.contains("鱼")) return foodName.contains("鱼");
        if (containsAny(allergy, "牛奶", "奶", "乳")) return containsAny(foodName, "奶", "乳");
        if (allergy.contains("蛋")) return foodName.contains("蛋");
        if (allergy.contains("大豆")) return containsAny(foodName, "豆腐", "豆浆", "黄豆", "大豆", "豆干", "豆皮");
        if (allergy.contains("小麦") || allergy.contains("麸质")) return containsAny(foodName, "小麦", "面粉", "面包", "馒头", "花卷", "面条", "饼", "麦");
        return false;
    }

    private static boolean containsAny(String value, String... keywords) {
        for (String keyword : keywords) if (value.contains(keyword)) return true;
        return false;
    }

    private static List<Map<String, String>> parse(String content) {
        List<Map<String, String>> blocks = new ArrayList<Map<String, String>>();
        Map<String, String> current = new LinkedHashMap<String, String>();
        for (String raw : content.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            if ("===".equals(line)) {
                if (!current.isEmpty()) blocks.add(current);
                current = new LinkedHashMap<String, String>();
                continue;
            }
            int separator = line.indexOf(':');
            if (separator > 0) current.put(line.substring(0, separator).trim(), line.substring(separator + 1).trim());
        }
        if (!current.isEmpty()) blocks.add(current);
        return blocks;
    }

    private static String readResource() {
        ClassPathResource resource = new ClassPathResource(RESOURCE);
        if (!resource.exists()) throw new BusinessException("微量营养素档案缺失：" + RESOURCE);
        StringBuilder builder = new StringBuilder();
        try (InputStream input = resource.getInputStream();
             BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            String line = reader.readLine();
            if (line != null && line.startsWith("\uFEFF")) line = line.substring(1);
            while (line != null) {
                builder.append(line).append('\n');
                line = reader.readLine();
            }
        } catch (Exception exception) {
            throw new BusinessException("微量营养素档案读取失败：" + exception.getMessage());
        }
        return builder.toString();
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private static final class Profile {
        private final String food;
        private final String source;
        private final String calcium;
        private final String iron;
        private final String zinc;
        private final String vitaminA;
        private final String vitaminC;
        private final String sodium;
        private final List<String> allergens;

        private Profile(Map<String, String> values) {
            food = trim(values.get("food"));
            source = trim(values.get("source"));
            calcium = trim(values.get("calcium"));
            iron = trim(values.get("iron"));
            zinc = trim(values.get("zinc"));
            vitaminA = trim(values.get("vitaminA"));
            vitaminC = trim(values.get("vitaminC"));
            sodium = trim(values.get("sodium"));
            String value = trim(values.get("allergens"));
            allergens = value.isEmpty() ? Collections.<String>emptyList() : Arrays.asList(value.split("\\|"));
        }

        private KnowledgeChunk toChunk() {
            KnowledgeChunk chunk = new KnowledgeChunk();
            chunk.setId("PROFILE-" + food);
            chunk.setType("food-profile");
            chunk.setCode("PROFILE-" + food);
            chunk.setTitle(food + "微量营养素与过敏原");
            chunk.setSource(source);
            chunk.setText("食物：" + food + "。每100克可食部：钙" + value(calcium) + "、铁" + value(iron)
                    + "、锌" + value(zinc) + "、维生素A" + value(vitaminA) + "、维生素C" + value(vitaminC)
                    + "、钠" + value(sodium) + "。原成分表未收录项明确显示为未收录。过敏原标签："
                    + (allergens.isEmpty() ? "无" : String.join("、", allergens)) + "。");
            return chunk;
        }

        private static String value(String value) {
            return value == null || value.trim().isEmpty() ? "未收录" : value.trim();
        }
    }
}
