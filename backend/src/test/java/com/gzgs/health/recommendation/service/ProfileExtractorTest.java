package com.gzgs.health.recommendation.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 对话式档案抽取：本地规则从自然语言里取身高、体重、目标、口味与忌口，并做白名单与范围校验。 */
class ProfileExtractorTest {

    @Test
    void shouldExtractHeightWeightGoalPreferenceAndAllergy() {
        Map<String, Object> profile = ProfileExtractor.sanitize(ProfileExtractor.extract(
                "我身高175，体重78公斤，想减脂，忌口虾，口味清淡，平时中度活动"));

        assertEquals(0, new BigDecimal("175.0").compareTo((BigDecimal) profile.get("height")));
        assertEquals(0, new BigDecimal("78.0").compareTo((BigDecimal) profile.get("weight")));
        assertEquals("减脂", profile.get("fitnessGoal"));
        assertEquals("中度活动", profile.get("activityLevel"));
        assertTrue(strings(profile.get("dietaryPreferences")).contains("清淡"), String.valueOf(profile));
        assertTrue(strings(profile.get("allergies")).contains("虾"), String.valueOf(profile));
    }

    @Test
    void shouldTreatNoSpicyAsLightFlavourInsteadOfSpicy() {
        Map<String, Object> profile = ProfileExtractor.sanitize(ProfileExtractor.extract(
                "178cm 68kg 增肌 不吃辣"));

        assertEquals(0, new BigDecimal("178.0").compareTo((BigDecimal) profile.get("height")));
        assertEquals(0, new BigDecimal("68.0").compareTo((BigDecimal) profile.get("weight")));
        assertEquals("增肌", profile.get("fitnessGoal"));
        List<String> preferences = strings(profile.get("dietaryPreferences"));
        assertTrue(preferences.contains("清淡"), String.valueOf(preferences));
        assertFalse(preferences.contains("辛香"), "“不吃辣”不应被识别成喜欢辛香：" + preferences);
        assertNull(profile.get("allergies"));
    }

    @Test
    void shouldConvertJinToKilogram() {
        Map<String, Object> profile = ProfileExtractor.sanitize(ProfileExtractor.extract("我体重140斤，想减肥"));

        assertEquals(0, new BigDecimal("70.0").compareTo((BigDecimal) profile.get("weight")));
        assertEquals("减脂", profile.get("fitnessGoal"));
    }

    @Test
    void shouldRejectOutOfRangeNumbers() {
        Map<String, Object> profile = ProfileExtractor.sanitize(ProfileExtractor.extract("身高400，体重500"));

        assertNull(profile.get("height"), "身高超出 100~250 应被丢弃");
        assertNull(profile.get("weight"), "体重超出 20~300 应被丢弃");
        assertEquals(Arrays.asList("height", "weight", "fitnessGoal"), ProfileExtractor.missing(profile));
    }

    @Test
    void shouldExtractAllergyFromBeforeKeywordPhrase() {
        Map<String, Object> profile = ProfileExtractor.sanitize(ProfileExtractor.extract("我对海鲜过敏，别的不忌口"));

        assertTrue(strings(profile.get("allergies")).contains("海鲜"), String.valueOf(profile));
    }

    @Test
    void shouldNormalizeFullWidthDigitsAndUnits() {
        Map<String, Object> profile = ProfileExtractor.sanitize(ProfileExtractor.extract("身高１７５公分，体重６５千克"));

        assertEquals(0, new BigDecimal("175.0").compareTo((BigDecimal) profile.get("height")));
        assertEquals(0, new BigDecimal("65.0").compareTo((BigDecimal) profile.get("weight")));
    }

    @Test
    void shouldDropValuesOutsideWhitelist() {
        Map<String, Object> raw = new LinkedHashMap<String, Object>();
        raw.put("fitnessGoal", "壮汉");
        raw.put("activityLevel", "超级活动");
        raw.put("dietaryPreferences", Arrays.asList("中式", "随便吃"));
        raw.put("allergies", Arrays.asList("虾", "陨石"));

        Map<String, Object> profile = ProfileExtractor.sanitize(raw);

        assertNull(profile.get("fitnessGoal"), String.valueOf(profile));
        assertNull(profile.get("activityLevel"), String.valueOf(profile));
        assertEquals(Arrays.asList("中式"), strings(profile.get("dietaryPreferences")));
        assertEquals(Arrays.asList("虾"), strings(profile.get("allergies")));
    }

    @Test
    void shouldMergeListsAsUnionAndLetLocalScalarsWin() {
        Map<String, Object> byModel = new LinkedHashMap<String, Object>();
        byModel.put("height", new BigDecimal("180"));
        byModel.put("fitnessGoal", "增肌");
        byModel.put("allergies", Arrays.asList("牛奶"));
        Map<String, Object> local = new LinkedHashMap<String, Object>();
        local.put("height", new BigDecimal("175"));
        local.put("allergies", Arrays.asList("虾"));

        Map<String, Object> merged = ProfileExtractor.merge(byModel, local);

        assertEquals(0, new BigDecimal("175").compareTo((BigDecimal) merged.get("height")), "本地规则优先");
        assertEquals("增肌", merged.get("fitnessGoal"));
        assertEquals(Arrays.asList("牛奶", "虾"), strings(merged.get("allergies")), "列表取并集");
    }

    @SuppressWarnings("unchecked")
    private List<String> strings(Object value) {
        return value == null ? new java.util.ArrayList<String>() : (List<String>) value;
    }
}
