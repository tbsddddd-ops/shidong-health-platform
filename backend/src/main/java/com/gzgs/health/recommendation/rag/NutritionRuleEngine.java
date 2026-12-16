package com.gzgs.health.recommendation.rag;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 营养学规则引擎。区间取自知识库中 type=range 的条目（膳食指南条款与膳食营养素参考摄入量），
 * 对候选菜品做区间校验并给出降权系数，对全天方案做供能比与食物组用量校验。
 * 脂肪供能比只在全天层面校验：脂肪分散在多道菜里，单菜口径会把正常配菜判为超限。
 */
public class NutritionRuleEngine {
    private static final List<String> FIBER_CATEGORIES = Arrays.asList("蔬菜", "水果", "主食");
    private static final double PENALTY_FLOOR = 0.5;

    private final Map<String, KnowledgeChunk> rulesByTarget = new LinkedHashMap<String, KnowledgeChunk>();
    private final Map<String, KnowledgeChunk> groupRules = new LinkedHashMap<String, KnowledgeChunk>();

    public NutritionRuleEngine(List<KnowledgeChunk> chunks) {
        for (KnowledgeChunk chunk : chunks) {
            if (!chunk.isRange() || chunk.getTarget() == null) {
                continue;
            }
            if (chunk.getTarget().startsWith("plan-group:")) {
                groupRules.put(chunk.getTarget().substring("plan-group:".length()), chunk);
            } else {
                rulesByTarget.put(chunk.getTarget(), chunk);
            }
        }
    }

    public List<KnowledgeChunk> rangeRules() {
        List<KnowledgeChunk> rules = new ArrayList<KnowledgeChunk>(rulesByTarget.values());
        rules.addAll(groupRules.values());
        return rules;
    }

    /** 取指定规则或食物组的推荐区间上限（target 形如 plan-fat-ratio 或 plan-group:烹调油），未收录时返回 null */
    public Double upperBound(String target) {
        if (target == null) {
            return null;
        }
        KnowledgeChunk rule = target.startsWith("plan-group:")
                ? groupRules.get(target.substring("plan-group:".length())) : rulesByTarget.get(target);
        return rule == null ? null : rule.getMax();
    }

    public DishVerdict judgeDish(KnowledgeChunk dish, String goal) {
        List<RuleHit> hits = new ArrayList<RuleHit>();
        double penalty = 1.0;
        if (dish == null || dish.getCalories() == null || dish.getCalories() <= 0) {
            return new DishVerdict(hits, penalty);
        }
        boolean loseWeight = "减脂".equals(goal);

        if (loseWeight) {
            RuleHit densityHit = evaluate("dish-energy-density", dish.getCalories());
            if (densityHit != null) {
                double factor = densityHit.getDeviation() > 0.30 ? 0.80 : 0.90;
                densityHit.setFactor(factor);
                hits.add(densityHit);
                penalty *= factor;
            }
        }

        if (fiberCategory(dish.getCategory()) != null && dish.getFiber() != null) {
            RuleHit fiberHit = evaluate("dish-fiber-density", dish.getFiber());
            if (fiberHit != null) {
                fiberHit.setFactor(0.95);
                hits.add(fiberHit);
                penalty *= 0.95;
            }
        }

        return new DishVerdict(hits, Math.max(PENALTY_FLOOR, penalty));
    }

    /**
     * 纤维密度判据适用的食物类别。食材级的 category 本身就是食物类别；
     * 菜品级（菜谱）的 category 是菜品类型，先映射到食物类别再判定，荤菜不参与。
     */
    private static String fiberCategory(String category) {
        if (category == null) {
            return null;
        }
        if ("素菜".equals(category) || "汤".equals(category)) {
            return "蔬菜";
        }
        if ("加餐".equals(category)) {
            return "水果";
        }
        return FIBER_CATEGORIES.contains(category) ? category : null;
    }

    public Map<String, Object> checkPlan(Map<String, BigDecimal> totals, Map<String, BigDecimal> groupGrams,
                                        String goal) {
        Map<String, Object> energyRatio = new LinkedHashMap<String, Object>();
        Map<String, Object> foodGroup = new LinkedHashMap<String, Object>();
        List<String> tips = new ArrayList<String>();

        double calories = value(totals.get("calories"));
        if (calories > 0) {
            addRatio(energyRatio, tips, "plan-protein-ratio", "蛋白质供能比",
                    value(totals.get("protein")) * 4 / calories * 100, goal, "蛋白质");
            addRatio(energyRatio, tips, "plan-fat-ratio", "脂肪供能比",
                    value(totals.get("fat")) * 9 / calories * 100, goal, "脂肪");
            addRatio(energyRatio, tips, "plan-carb-ratio", "碳水化合物供能比",
                    value(totals.get("carbs")) * 4 / calories * 100, goal, "碳水化合物");
        }

        for (Map.Entry<String, KnowledgeChunk> entry : groupRules.entrySet()) {
            BigDecimal grams = groupGrams.get(entry.getKey());
            double amount = grams == null ? 0 : grams.doubleValue();
            Map<String, Object> item = rangeItem(entry.getValue(), amount, "全天用量");
            foodGroup.put(entry.getKey(), item);
            if (!Boolean.TRUE.equals(item.get("within"))) {
                tips.add("全天" + entry.getKey() + "用量" + number(amount) + "g，"
                        + (amount > entry.getValue().getMax() ? "高于" : "低于")
                        + "膳食指南推荐区间" + number(entry.getValue().getMin()) + "~"
                        + number(entry.getValue().getMax()) + "g，可据此调整该组食物的取用量。");
            }
        }

        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("energyRatio", energyRatio);
        result.put("foodGroup", foodGroup);
        result.put("tips", tips);
        return result;
    }

    private void addRatio(Map<String, Object> target, List<String> tips, String ruleTarget, String label,
                          double ratio, String goal, String nutrient) {
        KnowledgeChunk rule = rulesByTarget.get(ruleTarget);
        if (rule == null) {
            return;
        }
        Map<String, Object> item = rangeItem(rule, ratio, label);
        boolean lowerBoundOnly = "plan-protein-ratio".equals(ruleTarget);
        if (lowerBoundOnly && ratio > rule.getMax()) {
            item.put("within", true);
            item.put("note", "健身人群蛋白质供能比常高于一般人群可接受范围上限，本项目只校验下限");
        }
        target.put(nutrient, item);
        if (!Boolean.TRUE.equals(item.get("within"))) {
            tips.add(label + number(ratio) + rule.getUnit() + "，"
                    + (ratio > max(rule) ? "高于" : "低于") + "推荐区间"
                    + number(rule.getMin()) + "~" + number(rule.getMax()) + rule.getUnit()
                    + "（" + rule.getSource() + "），建议调整" + nutrient + "来源或取用量。");
        }
    }

    private Map<String, Object> rangeItem(KnowledgeChunk rule, double value, String label) {
        Map<String, Object> item = new LinkedHashMap<String, Object>();
        item.put("label", label);
        item.put("value", round(value));
        item.put("min", rule.getMin());
        item.put("max", rule.getMax());
        item.put("unit", rule.getUnit());
        item.put("within", value >= min(rule) && value <= max(rule));
        item.put("ruleCode", rule.getCode());
        item.put("source", rule.getSource());
        return item;
    }

    private RuleHit evaluate(String target, Double value) {
        KnowledgeChunk rule = rulesByTarget.get(target);
        if (rule == null || value == null) {
            return null;
        }
        if (max(rule) > 0 && value > rule.getMax()) {
            RuleHit hit = new RuleHit(rule, value, "超出上限");
            hit.setDeviation((value - rule.getMax()) / rule.getMax());
            return hit;
        }
        if (min(rule) > 0 && value < rule.getMin()) {
            RuleHit hit = new RuleHit(rule, value, "低于下限");
            hit.setDeviation((rule.getMin() - value) / rule.getMin());
            return hit;
        }
        return null;
    }

    private static double min(KnowledgeChunk rule) {
        return rule.getMin() == null ? 0 : rule.getMin().doubleValue();
    }

    private static double max(KnowledgeChunk rule) {
        return rule.getMax() == null ? 0 : rule.getMax().doubleValue();
    }

    private static double value(BigDecimal number) {
        return number == null ? 0 : number.doubleValue();
    }

    static double round(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    /** 统一的数值展示格式：整数不带小数，其余最多保留一位小数 */
    public static String number(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    public static class RuleHit {
        private final KnowledgeChunk rule;
        private final double value;
        private final String direction;
        private double deviation;
        private double factor;

        RuleHit(KnowledgeChunk rule, double value, String direction) {
            this.rule = rule;
            this.value = value;
            this.direction = direction;
        }

        public KnowledgeChunk getRule() {
            return rule;
        }

        public double getValue() {
            return value;
        }

        public String getDirection() {
            return direction;
        }

        public double getDeviation() {
            return deviation;
        }

        void setDeviation(double deviation) {
            this.deviation = deviation;
        }

        public double getFactor() {
            return factor;
        }

        void setFactor(double factor) {
            this.factor = factor;
        }

        public Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<String, Object>();
            map.put("ruleCode", rule.getCode());
            map.put("title", rule.getTitle());
            map.put("source", rule.getSource());
            map.put("value", round(value));
            map.put("min", rule.getMin());
            map.put("max", rule.getMax());
            map.put("unit", rule.getUnit());
            map.put("direction", direction);
            map.put("factor", factor);
            return map;
        }
    }

    public static class DishVerdict {
        private final List<RuleHit> hits;
        private final double penalty;

        DishVerdict(List<RuleHit> hits, double penalty) {
            this.hits = hits;
            this.penalty = penalty;
        }

        public List<RuleHit> getHits() {
            return hits;
        }

        public double getPenalty() {
            return penalty;
        }

        public boolean withinRange() {
            return hits.isEmpty();
        }
    }
}
