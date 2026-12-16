package com.gzgs.health.recommendation.rag;

import com.gzgs.health.diet.entity.FoodDictionary;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FoodProfileLibraryTest {
    @Test
    void shouldLoadMicroProfilesAndIndexThem() {
        FoodProfileLibrary library = FoodProfileLibrary.load();
        assertEquals(936, library.size());
        assertEquals(936, library.chunks().size());
        assertTrue(library.chunks().stream().anyMatch(chunk -> chunk.getTitle().contains("豆腐")));
    }

    @Test
    void shouldMatchStructuredAndFallbackAllergens() {
        FoodProfileLibrary library = FoodProfileLibrary.load();
        assertTrue(library.isAllergenic(food("豆腐"), Arrays.asList("大豆")));
        assertTrue(library.isAllergenic(food("馒头"), Arrays.asList("小麦")));
        assertTrue(library.isAllergenic(food("酸奶"), Arrays.asList("牛奶")));
        assertTrue(library.isAllergenic(food("三文鱼"), Arrays.asList("鱼")));
        assertFalse(library.isAllergenic(food("鸡胸肉"), Arrays.asList("大豆", "牛奶")));
    }

    private FoodDictionary food(String name) {
        FoodDictionary food = new FoodDictionary();
        food.setName(name);
        return food;
    }
}
