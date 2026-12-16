package com.gzgs.health.recommendation.rag;

import lombok.Data;

/**
 * 知识库条目（切分后的知识块）。菜品条目由食物字典构建，条款与区间条目来自
 * classpath:knowledge/nutrition_knowledge.txt。
 */
@Data
public class KnowledgeChunk {
    private String id;
    private String type;
    private String code;
    private String title;
    private String source;
    private String text;
    private Long foodId;
    private String category;
    private String cuisine;
    private String taste;
    private String goals;
    private Double calories;
    private Double protein;
    private Double fat;
    private Double carbs;
    private Double fiber;
    private Double min;
    private Double max;
    private String unit;
    private String target;
    private String group;

    public boolean isDish() {
        return "dish".equals(type);
    }

    public boolean isRange() {
        return "range".equals(type);
    }

    public String retrievalText() {
        StringBuilder builder = new StringBuilder();
        append(builder, title);
        append(builder, code);
        append(builder, category);
        append(builder, cuisine);
        append(builder, taste);
        append(builder, goals);
        append(builder, text);
        return builder.toString().trim();
    }

    private void append(StringBuilder builder, String value) {
        if (value != null && !value.trim().isEmpty()) {
            builder.append(value.trim()).append(' ');
        }
    }
}
