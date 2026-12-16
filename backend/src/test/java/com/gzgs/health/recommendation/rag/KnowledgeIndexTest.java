package com.gzgs.health.recommendation.rag;

import com.gzgs.health.diet.entity.FoodDictionary;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KnowledgeIndexTest {
    private final KnowledgeBaseLoader loader = new KnowledgeBaseLoader();

    @Test
    void shouldChunkKnowledgeBaseIntoUniqueChunks() {
        List<KnowledgeChunk> chunks = loader.load(Arrays.asList(dish(1L, "鸡胸肉", "蛋白质")));
        assertFalse(chunks.isEmpty());
        Set<String> ids = new HashSet<String>();
        for (KnowledgeChunk chunk : chunks) {
            assertTrue(chunk.getId() != null && !chunk.getId().isEmpty());
            assertTrue(ids.add(chunk.getId()), "知识块ID重复：" + chunk.getId());
            assertTrue(chunk.getText() != null && !chunk.getText().trim().isEmpty());
            assertTrue(chunk.getSource() != null && !chunk.getSource().trim().isEmpty(), "知识块缺少出处：" + chunk.getId());
        }
        assertTrue(ids.contains("DISH-1"));
        assertTrue(ids.contains("DG-2022-C1#1"));
    }

    @Test
    void shouldRankClauseContainingQueryTermsFirst() {
        KnowledgeIndex index = new KnowledgeIndex(loader.load(null));
        assertTrue(index.size() > 0);

        List<KnowledgeIndex.Hit> hits = index.search("公筷分餐 杜绝浪费", 3);
        assertFalse(hits.isEmpty());
        assertEquals("DG-2022-C8", hits.get(0).getChunk().getCode());
        assertTrue(hits.get(0).getScore() >= hits.get(hits.size() - 1).getScore());
    }

    @Test
    void shouldRetrieveEnergyRatioClauseWithinTopResults() {
        KnowledgeIndex index = new KnowledgeIndex(loader.load(null));
        List<KnowledgeIndex.Hit> hits = index.search("脂肪供能比 推荐区间", 3);
        assertFalse(hits.isEmpty());
        assertTrue(codes(hits).contains("DRI-AMDR-FAT"), "检索结果未命中脂肪供能比区间：" + codes(hits));
    }

    private Set<String> codes(List<KnowledgeIndex.Hit> hits) {
        Set<String> codes = new HashSet<String>();
        for (KnowledgeIndex.Hit hit : hits) {
            codes.add(hit.getChunk().getCode());
        }
        return codes;
    }

    @Test
    void shouldTokenizeLatinRunsAndChineseBigrams() {
        List<String> tokens = KnowledgeIndex.tokenize("SpringBoot 中餐 300g");
        assertTrue(tokens.contains("springboot"));
        assertTrue(tokens.contains("中餐"));
        assertTrue(tokens.contains("300g"));
        assertFalse(tokens.contains("SpringBoot"));
    }

    private FoodDictionary dish(Long id, String name, String category) {
        FoodDictionary food = new FoodDictionary();
        food.setId(id);
        food.setName(name);
        food.setCategory(category);
        food.setCuisine("中式");
        food.setTaste("清淡");
        food.setUnit("100克");
        food.setSuitableGoals("[\"增肌\"]");
        food.setCalories(BigDecimal.valueOf(165));
        food.setProtein(BigDecimal.valueOf(31));
        food.setFat(BigDecimal.valueOf(3.6));
        food.setCarbs(BigDecimal.ZERO);
        food.setFiber(BigDecimal.ZERO);
        food.setStatus(1);
        food.setIsTemplate(0);
        return food;
    }
}
