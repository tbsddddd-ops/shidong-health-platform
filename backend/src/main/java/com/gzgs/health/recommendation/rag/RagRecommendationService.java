package com.gzgs.health.recommendation.rag;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gzgs.health.common.JsonUtils;
import com.gzgs.health.diet.entity.FoodDictionary;
import com.gzgs.health.diet.mapper.FoodDictionaryMapper;
import com.gzgs.health.recommendation.entity.RecommendationItem;
import com.gzgs.health.user.entity.User;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 检索增强生成（Retrieval-Augmented Generation，RAG）链路编排：
 * 检索菜品营养知识库与膳食指南、膳食营养素参考摄入量条款，交由规则引擎做区间校验，
 * 再把知识片段与校验结果注入提示，由大语言模型生成可溯源解释。
 */
@Service
public class RagRecommendationService {
    private static final int TOP_K = 5;
    private static final int MODEL_CANDIDATES_PER_SLOT = 6;
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String SYSTEM_PROMPT = "你是健康饮食平台的营养方案说明助手。"
            + "只能依据用户提供的知识片段与校验结果作答，不得编造数值、文献、出处或结论；"
            + "每个结论后面用【编号】标注对应的知识片段。";

    private final FoodDictionaryMapper foodMapper;
    private final KnowledgeBaseLoader loader;
    private final LlmClient llmClient;
    private volatile KnowledgeIndex index;
    private volatile NutritionRuleEngine engine;
    private volatile FoodProfileLibrary profileLibrary;
    private volatile List<Recipe> recipes = new ArrayList<Recipe>();
    private volatile List<String> unresolvedIngredients = new ArrayList<String>();

    public RagRecommendationService(FoodDictionaryMapper foodMapper, KnowledgeBaseLoader loader,
                                    LlmClient llmClient) {
        this.foodMapper = foodMapper;
        this.loader = loader;
        this.llmClient = llmClient;
    }

    public int indexSize() {
        ensureIndex();
        return index.size();
    }

    public NutritionRuleEngine.DishVerdict judge(FoodDictionary food, String fitnessGoal) {
        ensureIndex();
        return engine.judgeDish(KnowledgeBaseLoader.toDishChunk(food), fitnessGoal);
    }

    /** 菜谱库中的复合菜品；推荐链路的最终输出对象 */
    public List<Recipe> recipes() {
        ensureIndex();
        return recipes;
    }

    /** 菜谱库中无法解析到食物字典的食材，用于数据核验 */
    public List<String> unresolvedIngredients() {
        ensureIndex();
        return unresolvedIngredients;
    }

    /** 对菜品的基准配方整体做区间校验（脂肪供能比、能量密度、纤维密度） */
    public NutritionRuleEngine.DishVerdict judgeRecipe(Recipe recipe, String fitnessGoal) {
        ensureIndex();
        return engine.judgeDish(KnowledgeBaseLoader.toRecipeChunk(recipe), fitnessGoal);
    }

    /**
     * 大模型只在规则已筛选的槽位候选中选菜，不允许新增菜品、计算克数或输出营养数字。
     * 返回 null 表示模型不可用或输出非法，由调用方使用确定性选菜。
     */
    public DishSelection selectDishSlots(User user, List<PlannedDish> candidates,
                                         Map<String, List<String>> mealSlots) {
        if (candidates == null || candidates.isEmpty() || mealSlots == null || mealSlots.isEmpty()
                || !llmClient.available()) {
            return DishSelection.fallback();
        }
        try {
            List<Map<String, Object>> slots = new ArrayList<Map<String, Object>>();
            List<String> allowedNames = new ArrayList<String>();
            for (Map.Entry<String, List<String>> meal : mealSlots.entrySet()) {
                for (int index = 0; index < meal.getValue().size(); index++) {
                    String slotId = slotId(meal.getKey(), index);
                    List<PlannedDish> options = slotCandidates(candidates, meal.getKey(), meal.getValue().get(index));
                    if (options.isEmpty()) {
                        continue;
                    }
                    Map<String, Object> slot = new LinkedHashMap<String, Object>();
                    slot.put("slotId", slotId);
                    slot.put("mealType", meal.getKey());
                    slot.put("dishType", meal.getValue().get(index));
                    List<Map<String, Object>> visible = new ArrayList<Map<String, Object>>();
                    for (PlannedDish option : options) {
                        Map<String, Object> candidate = new LinkedHashMap<String, Object>();
                        candidate.put("dishName", option.getDishName());
                        candidate.put("taste", option.getTaste());
                        candidate.put("calories", option.getCalories());
                        candidate.put("reason", option.getReason());
                        visible.add(candidate);
                        if (allowedNames.indexOf(option.getDishName()) < 0) {
                            allowedNames.add(option.getDishName());
                        }
                    }
                    slot.put("candidates", visible);
                    slots.add(slot);
                }
            }
            if (slots.isEmpty()) {
                return DishSelection.fallback();
            }
            Map<String, Object> payload = new LinkedHashMap<String, Object>();
            payload.put("goal", user.getFitnessGoal());
            payload.put("preferences", JsonUtils.toStringList(user.getDietaryPreferences(), new ArrayList<String>()));
            payload.put("slots", slots);
            String system = "你是饮食方案选菜器。只能从每个slotId的candidates中选择一道菜。"
                    + "必须覆盖全部slotId，每道菜全天最多使用一次，不得生成新菜或数字。"
                    + "只输出纯JSON，格式为{\"selections\":{\"slotId\":\"dishName\"}}，不要Markdown或解释。";
            String generated = llmClient.chat(system, "候选槽位：" + JsonUtils.toJson(payload));
            return parseSelection(generated, slots, allowedNames);
        } catch (Exception exception) {
            return DishSelection.fallback();
        }
    }

    /** 知识库中指定规则或食物组的区间上限（如 plan-fat-ratio、plan-group:烹调油），未收录时返回 null */
    public Double upperBound(String target) {
        ensureIndex();
        return engine.upperBound(target);
    }

    public boolean isAllergenic(FoodDictionary food, List<String> allergies) {
        ensureIndex();
        return profileLibrary.isAllergenic(food, allergies);
    }

    public int profileSize() {
        ensureIndex();
        return profileLibrary.size();
    }

    public Map<String, Object> search(String keyword, int topK) {
        ensureIndex();
        List<KnowledgeIndex.Hit> hits = index.search(keyword, topK);
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        for (KnowledgeIndex.Hit hit : hits) {
            items.add(hitMap(hit));
        }
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("keyword", keyword);
        result.put("indexSize", index.size());
        result.put("matches", items);
        return result;
    }

    public Map<String, Object> explain(User user, LocalDate date, Map<String, Object> target,
                                       Map<String, List<RecommendationItem>> meals,
                                       Map<String, BigDecimal> totals, Map<String, BigDecimal> groupGrams,
                                       List<Map<String, Object>> adjustments, boolean coldStart) {
        return explain(user, date, target, meals, null, totals, groupGrams, adjustments, coldStart);
    }

    /** 菜品级方案与食材级回退方案共用同一条说明链路；dishes 为空时按食材级餐次描述提示 */
    public Map<String, Object> explain(User user, LocalDate date, Map<String, Object> target,
                                       Map<String, List<RecommendationItem>> meals,
                                       Map<String, List<PlannedDish>> dishes,
                                       Map<String, BigDecimal> totals, Map<String, BigDecimal> groupGrams,
                                       List<Map<String, Object>> adjustments, boolean coldStart) {
        return explain(user, date, target, meals, dishes, totals, groupGrams, adjustments, coldStart,
                "RULE_FALLBACK");
    }

    /** selectionSource 区分模型受限选菜与规则回退，供接口和论文实验复现。 */
    public Map<String, Object> explain(User user, LocalDate date, Map<String, Object> target,
                                       Map<String, List<RecommendationItem>> meals,
                                       Map<String, List<PlannedDish>> dishes,
                                       Map<String, BigDecimal> totals, Map<String, BigDecimal> groupGrams,
                                       List<Map<String, Object>> adjustments, boolean coldStart,
                                       String selectionSource) {
        ensureIndex();
        String goal = user.getFitnessGoal();
        List<KnowledgeIndex.Hit> hits = index.search(query(user, meals, dishes, goal), TOP_K);
        Map<String, Object> checks = engine.checkPlan(totals, groupGrams, goal);
        List<String> tips = toStrings(checks.get("tips"));

        String prompt = prompt(user, date, target, meals, dishes, totals, hits, checks, adjustments, coldStart);
        String generated = llmClient.chat(SYSTEM_PROMPT, prompt);
        boolean fromModel = generated != null;
        String explanation = fromModel ? generated
                : localExplanation(user, date, target, totals, hits, checks, adjustments, coldStart);

        List<Map<String, Object>> retrieved = new ArrayList<Map<String, Object>>();
        for (KnowledgeIndex.Hit hit : hits) {
            retrieved.add(hitMap(hit));
        }
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("pipeline", "协同过滤候选生成 + 知识库检索增强 + 营养规则校验");
        result.put("indexSize", index.size());
        result.put("retrieved", retrieved);
        result.put("rangeChecks", checks);
        result.put("candidateAdjustments", adjustments);
        result.put("selectionSource", selectionSource == null ? "RULE_FALLBACK" : selectionSource);
        result.put("explanation", explanation);
        result.put("explanationSource", fromModel ? "大语言模型 API" : "本地模板（未配置大语言模型 API）");
        result.put("tips", tips);
        return result;
    }

    private DishSelection parseSelection(String generated, List<Map<String, Object>> slots,
                                         List<String> allowedNames) throws Exception {
        if (generated == null || generated.trim().isEmpty()) {
            return DishSelection.fallback();
        }
        String json = generated.trim();
        int start = json.indexOf('{');
        int end = json.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return DishSelection.fallback();
        }
        JsonNode selections = MAPPER.readTree(json.substring(start, end + 1)).path("selections");
        if (!selections.isObject()) {
            return DishSelection.fallback();
        }
        Map<String, String> selected = new LinkedHashMap<String, String>();
        Set<String> usedDishes = new LinkedHashSet<String>();
        for (Map<String, Object> slot : slots) {
            String slotId = String.valueOf(slot.get("slotId"));
            JsonNode choice = selections.path(slotId);
            if (!choice.isTextual()) {
                return DishSelection.fallback();
            }
            String dishName = choice.asText();
            boolean allowedInSlot = false;
            Object candidates = slot.get("candidates");
            if (candidates instanceof List) {
                for (Object candidate : (List<?>) candidates) {
                    if (candidate instanceof Map
                            && dishName.equals(String.valueOf(((Map<?, ?>) candidate).get("dishName")))) {
                        allowedInSlot = true;
                        break;
                    }
                }
            }
            if (!allowedInSlot || allowedNames.indexOf(dishName) < 0 || !usedDishes.add(dishName)) {
                return DishSelection.fallback();
            }
            selected.put(slotId, dishName);
        }
        return new DishSelection(selected, true);
    }

    private List<PlannedDish> slotCandidates(List<PlannedDish> candidates, String mealType, String dishType) {
        List<PlannedDish> applicable = new ArrayList<PlannedDish>();
        List<PlannedDish> fallback = new ArrayList<PlannedDish>();
        for (PlannedDish candidate : candidates) {
            if (!dishType.equals(candidate.getDishType())) {
                continue;
            }
            fallback.add(candidate);
            if (candidate.recipe().appliesTo(mealType)) {
                applicable.add(candidate);
            }
        }
        List<PlannedDish> ordered = applicable.isEmpty() ? fallback : applicable;
        return ordered.size() <= MODEL_CANDIDATES_PER_SLOT
                ? ordered : new ArrayList<PlannedDish>(ordered.subList(0, MODEL_CANDIDATES_PER_SLOT));
    }

    public static String slotId(String mealType, int typeIndex) {
        return mealType + "-" + typeIndex;
    }

    public static class DishSelection {
        private final Map<String, String> selections;
        private final boolean modelApplied;

        public DishSelection(Map<String, String> selections, boolean modelApplied) {
            this.selections = selections == null ? new LinkedHashMap<String, String>() : selections;
            this.modelApplied = modelApplied;
        }

        public static DishSelection fallback() {
            return new DishSelection(new LinkedHashMap<String, String>(), false);
        }

        public Map<String, String> getSelections() { return selections; }
        public boolean isModelApplied() { return modelApplied; }
        public String getSource() { return modelApplied ? "LLM_LIMITED" : "RULE_FALLBACK"; }
    }

    private Map<String, Object> hitMap(KnowledgeIndex.Hit hit) {
        KnowledgeChunk chunk = hit.getChunk();
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        map.put("id", chunk.getId());
        map.put("type", chunk.getType());
        map.put("title", chunk.getTitle());
        map.put("source", chunk.getSource());
        map.put("score", NutritionRuleEngine.round(hit.getScore()));
        map.put("text", chunk.getText());
        return map;
    }

    private String query(User user, Map<String, List<RecommendationItem>> meals,
                         Map<String, List<PlannedDish>> dishes, String goal) {
        StringBuilder builder = new StringBuilder();
        if (goal != null) {
            builder.append(goal).append(' ');
        }
        for (String preference : JsonUtils.toStringList(user.getDietaryPreferences(), new ArrayList<String>())) {
            builder.append(preference).append(' ');
        }
        Set<String> categories = new LinkedHashSet<String>();
        for (List<RecommendationItem> items : meals.values()) {
            for (RecommendationItem item : items) {
                if (item.getCategory() != null) {
                    categories.add(item.getCategory());
                }
            }
        }
        if (dishes != null) {
            for (List<PlannedDish> items : dishes.values()) {
                for (PlannedDish dish : items) {
                    if (dish.getDishType() != null) {
                        categories.add(dish.getDishType());
                    }
                    if (dish.getTaste() != null) {
                        categories.add(dish.getTaste());
                    }
                }
            }
        }
        for (String category : categories) {
            builder.append(category).append(' ');
        }
        builder.append("平衡膳食宝塔 膳食指南 推荐摄入量 推荐区间 供能比 食物多样 吃动平衡 蔬果 奶类 全谷 大豆 "
                + "膳食纤维 蛋白质 脂肪 碳水化合物 谷类 蔬菜 水果 蔬菜水果");
        return builder.toString();
    }

    private String prompt(User user, LocalDate date, Map<String, Object> target,
                          Map<String, List<RecommendationItem>> meals, Map<String, List<PlannedDish>> dishes,
                          Map<String, BigDecimal> totals,
                          List<KnowledgeIndex.Hit> hits, Map<String, Object> checks,
                          List<Map<String, Object>> adjustments, boolean coldStart) {
        StringBuilder builder = new StringBuilder();
        builder.append("【用户档案】健身目标：").append(user.getFitnessGoal());
        builder.append("；身高：").append(measure(user.getHeight(), "cm"));
        builder.append("；体重：").append(measure(user.getWeight(), "kg"));
        builder.append("；BMI：").append(bmi(user));
        builder.append("；口味偏好：").append(user.getDietaryPreferences());
        builder.append("；忌口：").append(user.getAllergies()).append('\n');
        builder.append("【日期】").append(date).append('\n');
        builder.append("【当日营养目标】").append(target).append('\n');
        builder.append("【方案合计】").append(totals).append('\n');
        builder.append("【推荐分支】").append(coldStart ? "冷启动（偏好与规则）" : "协同过滤候选生成").append('\n');
        String dishText = describeDishes(dishes);
        if (dishText.isEmpty()) {
            builder.append("【推荐餐次】").append(meals).append('\n');
        } else {
            builder.append("【推荐菜品】\n").append(dishText);
        }
        builder.append("【检索到的知识片段】\n");
        for (int index = 0; index < hits.size(); index++) {
            KnowledgeChunk chunk = hits.get(index).getChunk();
            builder.append('【').append(index + 1).append("】（").append(chunk.getSource()).append("）")
                    .append(chunk.getTitle()).append("：").append(chunk.getText()).append('\n');
        }
        builder.append("【区间校验结果】").append(checks).append('\n');
        builder.append("【候选降权与替换记录】").append(adjustments).append('\n');
        builder.append("请用120~200字说明这份方案为什么符合或偏离推荐区间，并给出可执行的调整建议；"
                + "每个结论后用【编号】标注依据，没有对应知识片段的结论不要写。");
        return builder.toString();
    }

    private String localExplanation(User user, LocalDate date, Map<String, Object> target,
                                    Map<String, BigDecimal> totals, List<KnowledgeIndex.Hit> hits,
                                    Map<String, Object> checks, List<Map<String, Object>> adjustments,
                                    boolean coldStart) {
        StringBuilder builder = new StringBuilder();
        builder.append(date).append("的方案以").append(user.getFitnessGoal()).append("为目标，");
        builder.append("热量目标").append(number(target == null ? null : target.get("calories"))).append("kcal，");
        builder.append("方案合计").append(number(totals.get("calories"))).append("kcal");
        builder.append("（蛋白质").append(number(totals.get("protein"))).append("g、脂肪")
                .append(number(totals.get("fat"))).append("g、碳水化合物")
                .append(number(totals.get("carbs"))).append("g）；");
        builder.append(coldStart ? "本次为冷启动分支，候选由口味偏好与健身目标生成。" : "候选由饮食历史协同过滤生成。");
        if (!hits.isEmpty()) {
            builder.append("依据【1】（").append(hits.get(0).getChunk().getSource()).append("）：")
                    .append(firstSentence(hits.get(0).getChunk().getText()));
        }
        appendRatio(builder, checks, "蛋白质");
        appendRatio(builder, checks, "脂肪");
        appendRatio(builder, checks, "碳水化合物");
        List<String> tips = toStrings(checks.get("tips"));
        if (!tips.isEmpty()) {
            builder.append("区间校验提示：").append(String.join(" ", tips));
        }
        if (adjustments.isEmpty()) {
            builder.append("全部候选均在推荐区间内，未触发降权或替换。");
        } else {
            builder.append("共").append(adjustments.size()).append("个候选被规则引擎降权或替换，示例：");
            builder.append(adjustments.get(0).get("foodName")).append(" ")
                    .append(adjustments.get(0).get("action")).append("（")
                    .append(adjustments.get(0).get("reason")).append("）。");
        }
        return builder.toString();
    }

    private void appendRatio(StringBuilder builder, Map<String, Object> checks, String nutrient) {
        Object value = checks.get("energyRatio");
        if (!(value instanceof Map)) {
            return;
        }
        Object item = ((Map<?, ?>) value).get(nutrient);
        if (!(item instanceof Map)) {
            return;
        }
        Map<?, ?> map = (Map<?, ?>) item;
        builder.append(nutrient).append("供能比").append(map.get("value")).append(map.get("unit"));
        if (Boolean.TRUE.equals(map.get("within"))) {
            builder.append("在推荐区间");
            if (map.get("note") != null) {
                builder.append("（").append(map.get("note")).append("）");
            }
        } else {
            builder.append(above(map) ? "高于推荐区间" : "低于推荐区间");
        }
        builder.append(map.get("min")).append("~").append(map.get("max")).append(map.get("unit")).append("；");
    }

    private boolean above(Map<?, ?> item) {
        Object value = item.get("value");
        Object max = item.get("max");
        if (value == null || max == null) {
            return true;
        }
        try {
            return Double.parseDouble(String.valueOf(value)) > Double.parseDouble(String.valueOf(max));
        } catch (NumberFormatException exception) {
            return true;
        }
    }

    private static String firstSentence(String text) {
        if (text == null) {
            return "";
        }
        int index = text.indexOf('\u3002');
        return index > 0 ? text.substring(0, index + 1) : text;
    }

    /** 身高体重等档案项未填写时明确标注，避免提示里出现 0 或 null */
    private static String measure(BigDecimal value, String unit) {
        return value == null || value.doubleValue() <= 0 ? "未填写"
                : NutritionRuleEngine.number(value.doubleValue()) + unit;
    }

    private static String bmi(User user) {
        BigDecimal height = user.getHeight();
        BigDecimal weight = user.getWeight();
        if (height == null || weight == null || height.doubleValue() <= 0 || weight.doubleValue() <= 0) {
            return "未填写";
        }
        double meters = height.doubleValue() / 100.0;
        return NutritionRuleEngine.number(weight.doubleValue() / (meters * meters));
    }

    /** 菜品级方案写成“餐次：菜名（类型/口味，热量，食材克数）”的提示文本，供大模型据此说明 */
    private static String describeDishes(Map<String, List<PlannedDish>> dishes) {
        if (dishes == null || dishes.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, List<PlannedDish>> meal : dishes.entrySet()) {
            if (meal.getValue().isEmpty()) {
                continue;
            }
            builder.append(meal.getKey()).append('：');
            for (PlannedDish dish : meal.getValue()) {
                builder.append(dish.getDishName()).append('（').append(dish.getDishType()).append('/')
                        .append(dish.getTaste()).append('，')
                        .append(NutritionRuleEngine.number(dish.getCalories().doubleValue())).append("kcal，");
                List<String> parts = new ArrayList<String>();
                for (PlannedDish.Ingredient ingredient : dish.getIngredients()) {
                    parts.add(ingredient.getFoodName() + " " + ingredient.getGrams().toPlainString() + "g");
                }
                builder.append(String.join("、", parts)).append("）；");
            }
            builder.append('\n');
        }
        return builder.toString();
    }

    private static String number(Object value) {
        if (value == null) {
            return "0";
        }
        if (value instanceof BigDecimal) {
            return NutritionRuleEngine.number(((BigDecimal) value).doubleValue());
        }
        try {
            return NutritionRuleEngine.number(Double.parseDouble(String.valueOf(value)));
        } catch (NumberFormatException exception) {
            return String.valueOf(value);
        }
    }

    @SuppressWarnings("unchecked")
    private static List<String> toStrings(Object value) {
        return value instanceof List ? (List<String>) value : new ArrayList<String>();
    }

    private void ensureIndex() {
        if (index != null) {
            return;
        }
        synchronized (this) {
            if (index != null) {
                return;
            }
            List<FoodDictionary> foods = foodMapper.selectList(new LambdaQueryWrapper<FoodDictionary>()
                    .eq(FoodDictionary::getStatus, 1).eq(FoodDictionary::getIsTemplate, 0));
            List<KnowledgeChunk> chunks = loader.load(foods);
            profileLibrary = FoodProfileLibrary.load();
            chunks.addAll(profileLibrary.chunks());
            engine = new NutritionRuleEngine(chunks);
            RecipeLibrary library = RecipeLibrary.load(foods);
            recipes = library.recipes();
            unresolvedIngredients = library.unresolvedIngredients();
            for (Recipe recipe : recipes) {
                chunks.add(KnowledgeBaseLoader.toRecipeChunk(recipe));
            }
            index = new KnowledgeIndex(chunks);
        }
    }
}
