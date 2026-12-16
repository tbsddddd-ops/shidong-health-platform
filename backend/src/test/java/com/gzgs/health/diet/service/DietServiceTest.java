package com.gzgs.health.diet.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.gzgs.health.diet.entity.DietRecord;
import com.gzgs.health.diet.entity.DietRequests;
import com.gzgs.health.diet.entity.FoodDictionary;
import com.gzgs.health.diet.mapper.DietRecordMapper;
import com.gzgs.health.diet.mapper.FoodDictionaryMapper;
import com.gzgs.health.fitness.mapper.FitnessRecordMapper;
import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DietServiceTest {
    @Mock private DietRecordMapper dietRecordMapper;
    @Mock private FoodDictionaryMapper foodMapper;
    @Mock private FitnessRecordMapper fitnessRecordMapper;
    @Mock private UserMapper userMapper;
    private DietService dietService;

    @BeforeEach
    void setUp() { dietService = new DietService(dietRecordMapper, foodMapper, fitnessRecordMapper, userMapper); }

    @Test
    void shouldCalculateMacronutrientsAndCloneRecord() {
        when(foodMapper.selectById(1L)).thenReturn(food(1L, "鸡胸肉", 165, 31, 3.6, 0));
        when(fitnessRecordMapper.selectCount(any(Wrapper.class))).thenReturn(0L);
        DietRequests.RecordRequest request = new DietRequests.RecordRequest();
        request.setFoodId(1L);
        request.setQuantity(new BigDecimal("150"));
        request.setMealType("午餐");
        request.setRecordDate(LocalDate.of(2026, 9, 14));

        DietRecord saved = dietService.add(7L, request);
        assertEquals(new BigDecimal("247.50"), saved.getCalories());
        assertEquals(new BigDecimal("46.50"), saved.getProtein());
        assertEquals(new BigDecimal("5.40"), saved.getFat());
        assertEquals(new BigDecimal("0.00"), saved.getCarbs());

        saved.setId(11L);
        when(dietRecordMapper.selectById(11L)).thenReturn(saved);
        DietRecord clone = dietService.cloneRecord(7L, 11L, LocalDate.of(2026, 9, 15));
        ArgumentCaptor<DietRecord> captor = ArgumentCaptor.forClass(DietRecord.class);
        verify(dietRecordMapper, times(2)).insert(captor.capture());
        assertEquals(LocalDate.of(2026, 9, 15), captor.getAllValues().get(1).getRecordDate());
        assertEquals(saved.getCalories(), captor.getAllValues().get(1).getCalories());
        assertEquals(clone.getFoodId(), captor.getAllValues().get(1).getFoodId());
    }

    @Test
    void shouldApplyTemplateAndRecalculateNutrition() {
        FoodDictionary template = food(9L, "食堂均衡套餐", 373, 39, 5, 48);
        template.setIsTemplate(1);
        template.setTemplateItems("[{\"foodName\":\"糙米饭\",\"quantity\":150}]");
        when(foodMapper.selectById(9L)).thenReturn(template);
        when(foodMapper.selectOne(any(Wrapper.class))).thenReturn(food(2L, "糙米饭", 116, 2.6, 0.9, 25.6));
        when(fitnessRecordMapper.selectCount(any(Wrapper.class))).thenReturn(0L);

        List<DietRecord> records = dietService.applyTemplate(7L, 9L, LocalDate.of(2026, 9, 14), "午餐");
        assertEquals(1, records.size());
        assertEquals("糙米饭", records.get(0).getFoodName());
        assertEquals(new BigDecimal("174.00"), records.get(0).getCalories());
    }

    @Test
    void shouldAdjustCarbsForTrainingAndRestDays() {
        User user = new User();
        user.setGender("男"); user.setAge(28); user.setHeight(new BigDecimal("175")); user.setWeight(new BigDecimal("70"));
        user.setActivityLevel("中度活动"); user.setFitnessGoal("维持");
        when(userMapper.selectById(7L)).thenReturn(user);
        when(fitnessRecordMapper.selectCount(any(Wrapper.class))).thenReturn(1L, 0L);

        Map<String, Object> training = dietService.calculateTarget(7L, LocalDate.of(2026, 9, 14));
        Map<String, Object> rest = dietService.calculateTarget(7L, LocalDate.of(2026, 9, 15));
        assertTrue((Boolean) training.get("trainingDay"));
        assertEquals("训练日上调10%", training.get("carbAdjustment"));
        assertEquals("休息日下调10%", rest.get("carbAdjustment"));
        assertTrue(((BigDecimal) training.get("carbs")).compareTo((BigDecimal) rest.get("carbs")) > 0);
        assertMacroEnergyMatchesTarget(training);
        assertMacroEnergyMatchesTarget(rest);
    }

    private void assertMacroEnergyMatchesTarget(Map<String, Object> target) {
        double calories = ((BigDecimal) target.get("calories")).doubleValue();
        double macroEnergy = ((BigDecimal) target.get("protein")).doubleValue() * 4
                + ((BigDecimal) target.get("fat")).doubleValue() * 9
                + ((BigDecimal) target.get("carbs")).doubleValue() * 4;
        assertEquals(calories, macroEnergy, 0.05);
    }

    private FoodDictionary food(Long id, String name, double calories, double protein, double fat, double carbs) {
        FoodDictionary food = new FoodDictionary();
        food.setId(id); food.setName(name); food.setCategory("蛋白质"); food.setCuisine("中式"); food.setTaste("清淡");
        food.setCalories(BigDecimal.valueOf(calories)); food.setProtein(BigDecimal.valueOf(protein));
        food.setFat(BigDecimal.valueOf(fat)); food.setCarbs(BigDecimal.valueOf(carbs));
        food.setStatus(1); food.setIsTemplate(0);
        return food;
    }
}
