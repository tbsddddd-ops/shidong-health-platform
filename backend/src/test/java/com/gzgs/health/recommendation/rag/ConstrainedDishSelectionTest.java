package com.gzgs.health.recommendation.rag;

import com.gzgs.health.user.entity.User;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConstrainedDishSelectionTest {
    private final User user = user();

    @Test
    void acceptsOnlyOneAllowedCandidatePerSlot() {
        RagRecommendationService service = service("```json\n{\"selections\":{\"早餐-0\":\"燕麦粥\",\"早餐-1\":\"蒸蛋\"}}\n```");

        RagRecommendationService.DishSelection selection = service.selectDishSlots(user, candidates(), slots());

        assertTrue(selection.isModelApplied());
        assertEquals("LLM_LIMITED", selection.getSource());
        assertEquals("燕麦粥", selection.getSelections().get("早餐-0"));
        assertEquals("蒸蛋", selection.getSelections().get("早餐-1"));
    }

    @Test
    void rejectsCandidateFromAnotherSlot() {
        RagRecommendationService service = service("{\"selections\":{\"早餐-0\":\"蒸蛋\",\"早餐-1\":\"蒸蛋\"}}");

        RagRecommendationService.DishSelection selection = service.selectDishSlots(user, candidates(), slots());

        assertFalse(selection.isModelApplied());
        assertEquals("RULE_FALLBACK", selection.getSource());
    }

    @Test
    void rejectsMissingSlotAndNonJsonOutput() {
        RagRecommendationService service = service("我只推荐燕麦粥");

        RagRecommendationService.DishSelection selection = service.selectDishSlots(user, candidates(), slots());

        assertFalse(selection.isModelApplied());
    }

    @Test
    void fallsBackImmediatelyWithoutConfiguredModel() {
        RagRecommendationService service = new RagRecommendationService(null, null,
                new LlmClient("", "", "", 1000));

        RagRecommendationService.DishSelection selection = service.selectDishSlots(user, candidates(), slots());

        assertFalse(selection.isModelApplied());
        assertEquals("RULE_FALLBACK", selection.getSource());
    }

    private RagRecommendationService service(String response) {
        LlmClient client = new LlmClient("http://example.test", "test-key", "test-model", 1000) {
            @Override
            public boolean available() { return true; }
            @Override
            public String chat(String systemPrompt, String userPrompt) { return response; }
        };
        return new RagRecommendationService(null, null, client);
    }

    private List<PlannedDish> candidates() {
        List<PlannedDish> result = new ArrayList<PlannedDish>();
        result.add(candidate("燕麦粥", "主食"));
        result.add(candidate("全麦面包", "主食"));
        result.add(candidate("蒸蛋", "荤菜"));
        result.add(candidate("鸡胸肉", "荤菜"));
        return result;
    }

    private PlannedDish candidate(String name, String type) {
        Recipe recipe = new Recipe();
        recipe.setName(name);
        recipe.setDishType(type);
        recipe.setTaste("清淡");
        recipe.getMealSlots().add("早餐");
        PlannedDish dish = new PlannedDish(recipe);
        dish.setReason("测试候选");
        return dish;
    }

    private Map<String, List<String>> slots() {
        Map<String, List<String>> slots = new LinkedHashMap<String, List<String>>();
        slots.put("早餐", Arrays.asList("主食", "荤菜"));
        return slots;
    }

    private User user() {
        User result = new User();
        result.setId(1L);
        result.setFitnessGoal("减脂");
        result.setDietaryPreferences("[\"清淡\"]");
        return result;
    }
}
