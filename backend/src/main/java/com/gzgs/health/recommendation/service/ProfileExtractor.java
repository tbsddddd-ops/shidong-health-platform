package com.gzgs.health.recommendation.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 对话式档案收集：把用户自然语言里的身高、体重、年龄、目标、口味与忌口抽取成结构化字段。
 * 本地规则先抽，大模型只在配置可用时补充；两条来源的结果都要经过 {@link #sanitize} 的
 * 白名单与范围校验，避免不受控内容写入个人档案。
 */
public final class ProfileExtractor {
    public static final List<String> ACTIVITY_LEVELS =
            Arrays.asList("久坐", "轻度活动", "中度活动", "高度活动", "极高活动");
    public static final List<String> GOALS = Arrays.asList("增肌", "减脂", "维持");
    public static final List<String> PREFERENCES =
            Arrays.asList("中式", "西式", "清淡", "咸香", "鲜香", "酸甜", "甜", "辛香");
    /** 需要补齐才能出方案的关键字段 */
    public static final List<String> REQUIRED = Arrays.asList("height", "weight", "fitnessGoal");

    private static final BigDecimal HEIGHT_MIN = BigDecimal.valueOf(100);
    private static final BigDecimal HEIGHT_MAX = BigDecimal.valueOf(250);
    private static final BigDecimal WEIGHT_MIN = BigDecimal.valueOf(20);
    private static final BigDecimal WEIGHT_MAX = BigDecimal.valueOf(300);

    private static final Pattern HEIGHT_KEYWORD = Pattern.compile("(?:身高|高度)\\s*[:：]?\\s*(\\d{2,3}(?:\\.\\d)?)");
    private static final Pattern HEIGHT_UNIT = Pattern.compile("(\\d{2,3}(?:\\.\\d)?)\\s*(?:cm|CM|Cm|厘米|公分)");
    private static final Pattern WEIGHT_KEYWORD =
            Pattern.compile("(?:体重|重量)\\s*[:：]?\\s*(\\d{2,3}(?:\\.\\d)?)\\s*(斤|kg|公斤)?");
    private static final Pattern WEIGHT_UNIT = Pattern.compile("(\\d{2,3}(?:\\.\\d)?)\\s*(斤|kg|公斤)");
    private static final Pattern AGE = Pattern.compile("(\\d{1,2})\\s*(?:岁|周岁)");
    private static final Pattern GENDER = Pattern.compile("(男|女)(?:生|性|士)?");
    private static final Pattern ALLERGY_BEFORE = Pattern.compile("(?:对|对于)?([^，。；、,.\\s]{1,10})过敏");
    private static final Pattern ALLERGY_AFTER =
            Pattern.compile("(?:忌口|忌食|不吃|不能吃|避免|不要放|别放|去掉)([^，。；、,.\\s]{0,14})");

    private static final Map<String, String> ALLERGY_KEYWORDS = new LinkedHashMap<String, String>();
    private static final Map<String, String> PREFERENCE_KEYWORDS = new LinkedHashMap<String, String>();
    private static final Map<String, String> GOAL_KEYWORDS = new LinkedHashMap<String, String>();
    private static final Map<String, String> ACTIVITY_KEYWORDS = new LinkedHashMap<String, String>();
    /** 辣味正向表达 */
    private static final List<String> SPICY_POSITIVE =
            Arrays.asList("喜欢吃辣", "爱吃辣", "无辣不欢", "能吃辣", "麻辣", "川菜", "湘菜", "重辣", "中辣", "变态辣", "辣一点", "要辣");
    /** 辣味否定表达 */
    private static final List<String> SPICY_NEGATIVE =
            Arrays.asList("不辣", "不吃辣", "不喜欢辣", "别放辣", "不要辣", "忌辣", "怕辣", "受不了辣", "少辣", "微辣");

    static {
        allergy("虾", "虾", "龙虾", "虾仁", "基围虾", "对虾");
        allergy("牛奶", "牛奶", "乳制品", "奶制品", "奶油", "奶酪", "奶粉");
        allergy("鸡蛋", "鸡蛋", "蛋清", "蛋黄");
        allergy("花生", "花生");
        allergy("坚果", "坚果", "核桃", "杏仁", "腰果", "开心果", "榛子");
        allergy("海鲜", "海鲜", "贝类", "螃蟹", "蟹", "生蚝", "蛤蜊", "扇贝");
        allergy("鱼", "鱼", "鱼类");
        allergy("牛肉", "牛肉");
        allergy("羊肉", "羊肉");
        allergy("猪肉", "猪肉");
        allergy("大豆", "大豆", "黄豆", "豆浆", "豆制品");
        allergy("小麦", "小麦", "麸质", "面筋");
        allergy("芹菜", "芹菜");
        allergy("芒果", "芒果");

        preference("清淡", "清淡", "少油", "少盐", "口味淡", "清蒸", "水煮", "不辣", "不吃辣", "不喜欢辣", "别放辣");
        preference("中式", "中式", "中餐", "家常菜", "家常", "中国菜");
        preference("西式", "西式", "西餐", "沙拉", "轻食", "意面");
        preference("辛香", "辛香", "麻辣", "辣", "川菜", "湘菜", "喜欢吃辣", "无辣不欢");
        preference("咸香", "咸香", "重口", "口味重", "咸口");
        preference("鲜香", "鲜香", "鲜美", "鲜味");
        preference("酸甜", "酸甜", "糖醋", "酸口");
        preference("甜", "偏甜", "喜欢甜", "甜口");

        goal("增肌", "增肌", "增重", "长肌肉", "变壮", "练肌肉", "力量训练");
        goal("减脂", "减脂", "减肥", "减重", "瘦身", "掉秤", "塑形", "控制体重", "降低体脂");
        goal("维持", "维持", "保持", "不想变", "保持不变");

        activity("极高活动", "极高活动", "运动员", "专业训练", "每天两练", "一天两练");
        activity("高度活动", "高度活动", "每天运动", "每天锻炼", "每周6", "每周六", "每周7", "每周七");
        activity("中度活动", "中度活动", "每周3", "每周三", "每周4", "每周四", "每周5", "每周五");
        activity("轻度活动", "轻度活动", "偶尔运动", "每周1", "每周一", "每周2", "每周二", "很少运动");
        activity("久坐", "久坐", "不运动", "几乎不运动", "基本不运动", "长期坐着", "办公室");
    }

    /** 允许写入档案的忌口取值：本地规则与大模型抽取结果都收敛到这一集合 */
    public static final List<String> ALLERGENS =
            new ArrayList<String>(new LinkedHashSet<String>(ALLERGY_KEYWORDS.values()));

    private ProfileExtractor() {
    }

    /** 本地规则抽取，未配置大语言模型时同样可用 */
    public static Map<String, Object> extract(String text) {
        Map<String, Object> raw = new LinkedHashMap<String, Object>();
        if (text == null || text.trim().isEmpty()) {
            return raw;
        }
        String normalized = normalize(text);
        BigDecimal height = decimal(HEIGHT_KEYWORD, normalized);
        if (height == null) {
            height = decimal(HEIGHT_UNIT, normalized);
        }
        if (height != null) {
            raw.put("height", height);
        }
        Matcher weightMatcher = WEIGHT_KEYWORD.matcher(normalized);
        BigDecimal weight = null;
        boolean byJin = false;
        if (weightMatcher.find()) {
            weight = new BigDecimal(weightMatcher.group(1));
            byJin = "斤".equals(weightMatcher.group(2));
        } else {
            Matcher unitMatcher = WEIGHT_UNIT.matcher(normalized);
            if (unitMatcher.find()) {
                weight = new BigDecimal(unitMatcher.group(1));
                byJin = "斤".equals(unitMatcher.group(2));
            }
        }
        if (weight != null) {
            raw.put("weight", byJin ? weight.divide(BigDecimal.valueOf(2), 1, RoundingMode.HALF_UP) : weight);
        }
        Matcher ageMatcher = AGE.matcher(normalized);
        if (ageMatcher.find()) {
            raw.put("age", Integer.valueOf(ageMatcher.group(1)));
        }
        Matcher genderMatcher = GENDER.matcher(normalized);
        if (genderMatcher.find()) {
            raw.put("gender", genderMatcher.group(1));
        }
        String goal = firstMatch(normalized, GOAL_KEYWORDS);
        if (goal != null) {
            raw.put("fitnessGoal", goal);
        }
        String activity = firstMatch(normalized, ACTIVITY_KEYWORDS);
        if (activity != null) {
            raw.put("activityLevel", activity);
        }
        raw.put("dietaryPreferences", preferences(normalized));
        raw.put("allergies", allergies(normalized));
        return raw;
    }

    /** 白名单与范围校验，本地与大模型抽取结果都要过这一层 */
    public static Map<String, Object> sanitize(Map<String, Object> raw) {
        Map<String, Object> clean = new LinkedHashMap<String, Object>();
        if (raw == null) {
            return clean;
        }
        BigDecimal height = decimalValue(raw.get("height"));
        if (within(height, HEIGHT_MIN, HEIGHT_MAX)) {
            clean.put("height", height.setScale(1, RoundingMode.HALF_UP));
        }
        BigDecimal weight = decimalValue(raw.get("weight"));
        if (within(weight, WEIGHT_MIN, WEIGHT_MAX)) {
            clean.put("weight", weight.setScale(1, RoundingMode.HALF_UP));
        }
        BigDecimal age = decimalValue(raw.get("age"));
        if (within(age, BigDecimal.valueOf(10), BigDecimal.valueOf(100))) {
            clean.put("age", Integer.valueOf(age.intValue()));
        }
        String gender = text(raw.get("gender"));
        if ("男".equals(gender) || "女".equals(gender)) {
            clean.put("gender", gender);
        }
        String goal = text(raw.get("fitnessGoal"));
        if (GOALS.contains(goal)) {
            clean.put("fitnessGoal", goal);
        }
        String activity = text(raw.get("activityLevel"));
        if (ACTIVITY_LEVELS.contains(activity)) {
            clean.put("activityLevel", activity);
        }
        List<String> preferences = whitelist(raw.get("dietaryPreferences"), PREFERENCES, 8);
        if (!preferences.isEmpty()) {
            clean.put("dietaryPreferences", preferences);
        }
        List<String> allergies = whitelist(raw.get("allergies"), ALLERGENS, 10);
        if (!allergies.isEmpty()) {
            clean.put("allergies", allergies);
        }
        return clean;
    }

    /** 合并两次抽取结果：标量以 extra 为准，列表取并集 */
    public static Map<String, Object> merge(Map<String, Object> base, Map<String, Object> extra) {
        Map<String, Object> merged = new LinkedHashMap<String, Object>();
        if (base != null) {
            merged.putAll(base);
        }
        if (extra == null) {
            return merged;
        }
        for (Map.Entry<String, Object> entry : extra.entrySet()) {
            Object value = entry.getValue();
            if (value == null) {
                continue;
            }
            Object current = merged.get(entry.getKey());
            if (current instanceof List && value instanceof List) {
                LinkedHashSet<String> union = new LinkedHashSet<String>(strings(current));
                union.addAll(strings(value));
                merged.put(entry.getKey(), new ArrayList<String>(union));
            } else {
                merged.put(entry.getKey(), value);
            }
        }
        return merged;
    }

    /** 还缺哪些关键字段 */
    public static List<String> missing(Map<String, Object> collected) {
        List<String> missing = new ArrayList<String>();
        for (String key : REQUIRED) {
            if (collected == null || collected.get(key) == null) {
                missing.add(key);
            }
        }
        return missing;
    }

    private static List<String> allergies(String text) {
        LinkedHashSet<String> found = new LinkedHashSet<String>();
        Matcher before = ALLERGY_BEFORE.matcher(text);
        while (before.find()) {
            scan(found, before.group(1));
        }
        Matcher after = ALLERGY_AFTER.matcher(text);
        while (after.find()) {
            scan(found, after.group(1));
        }
        return new ArrayList<String>(found);
    }

    private static void scan(LinkedHashSet<String> found, String phrase) {
        if (phrase == null || phrase.isEmpty()) {
            return;
        }
        for (Map.Entry<String, String> entry : ALLERGY_KEYWORDS.entrySet()) {
            if (phrase.contains(entry.getValue())) {
                found.add(entry.getKey());
            }
        }
    }

    private static String firstMatch(String text, Map<String, String> keywords) {
        for (Map.Entry<String, String> entry : keywords.entrySet()) {
            if (text.contains(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    /**
     * 口味抽取。“不吃辣”“别放辣”这类否定表达要落到清淡，不能同时命中“辣”，
     * 因此辣味单独判定：先看正向表达，再看是否被否定。
     */
    private static List<String> preferences(String text) {
        LinkedHashSet<String> found = new LinkedHashSet<String>();
        for (Map.Entry<String, String> entry : PREFERENCE_KEYWORDS.entrySet()) {
            if (text.contains(entry.getKey())) {
                found.add(entry.getValue());
            }
        }
        if (containsAny(text, SPICY_POSITIVE)) {
            found.add("辛香");
        } else if (containsAny(text, SPICY_NEGATIVE)) {
            found.remove("辛香");
        }
        return new ArrayList<String>(found);
    }

    private static boolean containsAny(String text, List<String> keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    /** 全角数字、中文单位与常见写法归一化 */
    private static String normalize(String text) {
        StringBuilder builder = new StringBuilder(text.length());
        for (char ch : text.toCharArray()) {
            if (ch >= '０' && ch <= '９') {
                builder.append((char) (ch - '０' + '0'));
            } else if (ch == 'Ｋ' || ch == 'ｋ') {
                builder.append('k');
            } else if (ch == 'ｇ') {
                builder.append('g');
            } else if (ch == 'Ｃ' || ch == 'ｃ') {
                builder.append('c');
            } else if (ch == 'ｍ') {
                builder.append('m');
            } else {
                builder.append(ch);
            }
        }
        String normalized = builder.toString();
        return normalized.replace("千克", "公斤").replace("KG", "kg").replace("Kg", "kg")
                .replace("公分", "cm").replace("厘米", "cm");
    }

    private static BigDecimal decimal(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? new BigDecimal(matcher.group(1)) : null;
    }

    private static BigDecimal decimalValue(Object value) {
        if (value instanceof BigDecimal) {
            return (BigDecimal) value;
        }
        if (value instanceof Number) {
            return BigDecimal.valueOf(((Number) value).doubleValue());
        }
        String text = text(value);
        if (text.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(text);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static boolean within(BigDecimal value, BigDecimal min, BigDecimal max) {
        return value != null && value.compareTo(min) >= 0 && value.compareTo(max) <= 0;
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private static List<String> whitelist(Object value, List<String> allowed, int limit) {
        List<String> result = new ArrayList<String>();
        for (String item : strings(value)) {
            String trimmed = item.trim();
            if (trimmed.isEmpty() || trimmed.length() > 10) {
                continue;
            }
            if (allowed != null && !allowed.contains(trimmed)) {
                continue;
            }
            if (!result.contains(trimmed)) {
                result.add(trimmed);
            }
            if (result.size() >= limit) {
                break;
            }
        }
        return result;
    }

    private static List<String> strings(Object value) {
        List<String> values = new ArrayList<String>();
        if (value instanceof Iterable) {
            for (Object item : (Iterable<?>) value) {
                if (item != null) {
                    values.add(String.valueOf(item));
                }
            }
        } else if (value instanceof Object[]) {
            for (Object item : (Object[]) value) {
                if (item != null) {
                    values.add(String.valueOf(item));
                }
            }
        } else if (value instanceof String && !((String) value).trim().isEmpty()) {
            for (String item : ((String) value).split("[,，、\\s]+")) {
                if (!item.trim().isEmpty()) {
                    values.add(item.trim());
                }
            }
        }
        return values;
    }

    private static void allergy(String canonical, String... keywords) {
        for (String keyword : keywords) {
            ALLERGY_KEYWORDS.put(keyword, canonical);
        }
    }

    private static void preference(String canonical, String... keywords) {
        for (String keyword : keywords) {
            PREFERENCE_KEYWORDS.put(keyword, canonical);
        }
    }

    private static void goal(String canonical, String... keywords) {
        for (String keyword : keywords) {
            GOAL_KEYWORDS.put(keyword, canonical);
        }
    }

    private static void activity(String canonical, String... keywords) {
        for (String keyword : keywords) {
            ACTIVITY_KEYWORDS.put(keyword, canonical);
        }
    }
}
