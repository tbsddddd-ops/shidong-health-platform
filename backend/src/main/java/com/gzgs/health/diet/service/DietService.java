package com.gzgs.health.diet.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.gzgs.health.common.BusinessException;
import com.gzgs.health.common.JsonUtils;
import com.gzgs.health.diet.entity.DietRecord;
import com.gzgs.health.diet.entity.DietRequests;
import com.gzgs.health.diet.entity.FoodDictionary;
import com.gzgs.health.diet.mapper.DietRecordMapper;
import com.gzgs.health.diet.mapper.FoodDictionaryMapper;
import com.gzgs.health.fitness.entity.FitnessRecord;
import com.gzgs.health.fitness.mapper.FitnessRecordMapper;
import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.mapper.UserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DietService {
    private static final List<String> MEAL_TYPES = Arrays.asList("早餐", "午餐", "晚餐", "加餐");
    private static final int MAX_FOOD_RESULTS = 100;
    private static final int MAX_RECORD_RESULTS = 500;
    private final DietRecordMapper dietRecordMapper;
    private final FoodDictionaryMapper foodMapper;
    private final FitnessRecordMapper fitnessRecordMapper;
    private final UserMapper userMapper;

    public DietService(DietRecordMapper dietRecordMapper, FoodDictionaryMapper foodMapper,
                       FitnessRecordMapper fitnessRecordMapper, UserMapper userMapper) {
        this.dietRecordMapper = dietRecordMapper;
        this.foodMapper = foodMapper;
        this.fitnessRecordMapper = fitnessRecordMapper;
        this.userMapper = userMapper;
    }

    public List<FoodDictionary> foods(String keyword, Boolean templates) {
        return foods(keyword, templates, null);
    }

    public List<FoodDictionary> foods(String keyword, Boolean templates, Integer limit) {
        LambdaQueryWrapper<FoodDictionary> wrapper = new LambdaQueryWrapper<FoodDictionary>()
                .eq(FoodDictionary::getStatus, 1)
                .orderByAsc(FoodDictionary::getCategory).orderByAsc(FoodDictionary::getName);
        if (templates != null) wrapper.eq(FoodDictionary::getIsTemplate, templates ? 1 : 0);
        if (keyword != null && !keyword.trim().isEmpty()) wrapper.like(FoodDictionary::getName, keyword.trim());
        int safeLimit = limit == null ? MAX_FOOD_RESULTS : Math.max(1, Math.min(limit, MAX_FOOD_RESULTS));
        wrapper.last("LIMIT " + safeLimit);
        return foodMapper.selectList(wrapper);
    }

    public List<DietRecord> records(Long userId, LocalDate start, LocalDate end) {
        return dietRecordMapper.selectList(new LambdaQueryWrapper<DietRecord>()
                .eq(DietRecord::getUserId, userId)
                .ge(start != null, DietRecord::getRecordDate, start)
                .le(end != null, DietRecord::getRecordDate, end)
                .orderByDesc(DietRecord::getRecordDate).orderByDesc(DietRecord::getCreatedAt)
                .last("LIMIT " + MAX_RECORD_RESULTS));
    }

    @Transactional
    public DietRecord add(Long userId, DietRequests.RecordRequest request) {
        FoodDictionary food = requireFood(request.getFoodId());
        LocalDate date = request.getRecordDate() == null ? LocalDate.now() : request.getRecordDate();
        return saveRecord(userId, food, request.getQuantity(), request.getMealType(), date, request.getRemark());
    }

    @Transactional
    public DietRecord update(Long userId, Long id, DietRequests.UpdateRequest request) {
        DietRecord record = requireOwnedRecord(userId, id);
        if (request.getQuantity() != null) applyNutrition(record, requireFood(record.getFoodId()), request.getQuantity());
        if (request.getMealType() != null) record.setMealType(normalizeMealType(request.getMealType()));
        if (request.getRecordDate() != null) record.setRecordDate(request.getRecordDate());
        if (request.getRemark() != null) record.setRemark(request.getRemark());
        record.setIsTrainingDay(isTrainingDay(userId, record.getRecordDate()) ? 1 : 0);
        dietRecordMapper.updateById(record);
        return record;
    }

    @Transactional
    public DietRecord cloneRecord(Long userId, Long id, LocalDate targetDate) {
        DietRecord source = requireOwnedRecord(userId, id);
        DietRecord copy = new DietRecord();
        copy.setUserId(userId);
        copy.setFoodId(source.getFoodId());
        copy.setFoodName(source.getFoodName());
        copy.setMealType(source.getMealType());
        copy.setQuantity(source.getQuantity());
        copy.setCalories(source.getCalories());
        copy.setProtein(source.getProtein());
        copy.setFat(source.getFat());
        copy.setCarbs(source.getCarbs());
        copy.setRecordDate(targetDate == null ? LocalDate.now() : targetDate);
        copy.setIsTrainingDay(isTrainingDay(userId, copy.getRecordDate()) ? 1 : 0);
        copy.setRemark(source.getRemark());
        dietRecordMapper.insert(copy);
        return copy;
    }

    @Transactional
    public List<DietRecord> applyTemplate(Long userId, Long templateId, LocalDate date, String mealType) {
        FoodDictionary template = requireFood(templateId);
        if (template.getIsTemplate() == null || template.getIsTemplate() != 1) throw new BusinessException("所选食物不是套餐模板");
        List<Map<String, Object>> items = JsonUtils.read(template.getTemplateItems(),
                new TypeReference<List<Map<String, Object>>>() { }, new ArrayList<Map<String, Object>>());
        if (items.isEmpty()) throw new BusinessException("套餐模板内容为空");
        LocalDate targetDate = date == null ? LocalDate.now() : date;
        String targetMeal = normalizeMealType(mealType);
        List<DietRecord> records = new ArrayList<DietRecord>();
        for (Map<String, Object> item : items) {
            String foodName = String.valueOf(item.get("foodName"));
            BigDecimal quantity = new BigDecimal(String.valueOf(item.get("quantity")));
            FoodDictionary food = foodMapper.selectOne(new LambdaQueryWrapper<FoodDictionary>()
                    .eq(FoodDictionary::getName, foodName).eq(FoodDictionary::getStatus, 1));
            if (food != null) records.add(saveRecord(userId, food, quantity, targetMeal, targetDate, "套餐：" + template.getName()));
        }
        if (records.isEmpty()) throw new BusinessException("套餐模板中的食物不存在");
        return records;
    }

    public Map<String, Object> dailyReport(Long userId, LocalDate date) {
        LocalDate targetDate = date == null ? LocalDate.now() : date;
        List<DietRecord> records = records(userId, targetDate, targetDate);
        BigDecimal calories = BigDecimal.ZERO;
        BigDecimal protein = BigDecimal.ZERO;
        BigDecimal fat = BigDecimal.ZERO;
        BigDecimal carbs = BigDecimal.ZERO;
        for (DietRecord record : records) {
            calories = calories.add(nvl(record.getCalories()));
            protein = protein.add(nvl(record.getProtein()));
            fat = fat.add(nvl(record.getFat()));
            carbs = carbs.add(nvl(record.getCarbs()));
        }
        Map<String, Object> target = calculateTarget(userId, targetDate);
        Map<String, Object> report = new LinkedHashMap<String, Object>();
        report.put("date", targetDate);
        report.put("records", records);
        report.put("total", nutritionMap(calories, protein, fat, carbs));
        report.put("target", target);
        report.put("advice", buildAdvice(calories, protein, fat, carbs, target));
        report.put("trainingDay", isTrainingDay(userId, targetDate));
        return report;
    }

    public Map<String, Object> calculateTarget(Long userId, LocalDate date) {
        User user = userMapper.selectById(userId);
        if (user == null) throw new BusinessException(404, "用户不存在");
        double weight = user.getWeight() == null ? 0 : user.getWeight().doubleValue();
        double height = user.getHeight() == null ? 0 : user.getHeight().doubleValue();
        int age = user.getAge() == null || user.getAge() <= 0 ? 25 : user.getAge();
        boolean female = "女".equals(user.getGender());
        double bmr = weight <= 0 || height <= 0 ? 1600
                : 10 * weight + 6.25 * height - 5 * age + (female ? -161 : 5);
        double calories = bmr * activityFactor(user.getActivityLevel());
        if ("减脂".equals(user.getFitnessGoal())) calories *= 0.85;
        if ("增肌".equals(user.getFitnessGoal())) calories *= 1.10;
        calories = Math.max(female ? 1200 : 1500, calories);
        boolean trainingDay = isTrainingDay(userId, date);
        double proteinRatio = 0.25;
        double carbRatio = trainingDay ? 0.55 : 0.45;
        double fatRatio = 1 - proteinRatio - carbRatio;
        double protein = calories * proteinRatio / 4;
        double fat = calories * fatRatio / 9;
        double carbs = calories * carbRatio / 4;
        Map<String, Object> target = new LinkedHashMap<String, Object>();
        target.put("calories", round(calories));
        target.put("protein", round(protein));
        target.put("fat", round(fat));
        target.put("carbs", round(carbs));
        target.put("trainingDay", trainingDay);
        target.put("carbAdjustment", trainingDay ? "训练日上调10%" : "休息日下调10%");
        return target;
    }

    public boolean isTrainingDay(Long userId, LocalDate date) {
        Long count = fitnessRecordMapper.selectCount(new LambdaQueryWrapper<FitnessRecord>()
                .eq(FitnessRecord::getUserId, userId)
                .eq(FitnessRecord::getRecordDate, date)
                .eq(FitnessRecord::getIsRecoveryDay, 0));
        return count != null && count > 0;
    }

    private DietRecord saveRecord(Long userId, FoodDictionary food, BigDecimal quantity, String mealType,
                                  LocalDate date, String remark) {
        if (quantity == null || quantity.compareTo(BigDecimal.ZERO) <= 0) throw new BusinessException("食用量必须大于0");
        DietRecord record = new DietRecord();
        record.setUserId(userId);
        record.setFoodId(food.getId());
        record.setFoodName(food.getName());
        record.setMealType(normalizeMealType(mealType));
        record.setRecordDate(date);
        record.setRemark(remark);
        applyNutrition(record, food, quantity);
        record.setIsTrainingDay(isTrainingDay(userId, date) ? 1 : 0);
        dietRecordMapper.insert(record);
        return record;
    }

    private void applyNutrition(DietRecord record, FoodDictionary food, BigDecimal quantity) {
        if (quantity == null || quantity.compareTo(BigDecimal.ZERO) <= 0) throw new BusinessException("食用量必须大于0");
        BigDecimal ratio = quantity.divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP);
        record.setQuantity(quantity);
        record.setCalories(nvl(food.getCalories()).multiply(ratio).setScale(2, RoundingMode.HALF_UP));
        record.setProtein(nvl(food.getProtein()).multiply(ratio).setScale(2, RoundingMode.HALF_UP));
        record.setFat(nvl(food.getFat()).multiply(ratio).setScale(2, RoundingMode.HALF_UP));
        record.setCarbs(nvl(food.getCarbs()).multiply(ratio).setScale(2, RoundingMode.HALF_UP));
    }

    private FoodDictionary requireFood(Long foodId) {
        FoodDictionary food = foodId == null ? null : foodMapper.selectById(foodId);
        if (food == null || food.getStatus() == null || food.getStatus() != 1) throw new BusinessException("食物不存在");
        return food;
    }

    private DietRecord requireOwnedRecord(Long userId, Long id) {
        DietRecord record = dietRecordMapper.selectById(id);
        if (record == null || !record.getUserId().equals(userId)) throw new BusinessException(404, "饮食记录不存在");
        return record;
    }

    private String normalizeMealType(String mealType) {
        if (mealType == null || !MEAL_TYPES.contains(mealType)) throw new BusinessException("餐次必须为早餐、午餐、晚餐或加餐");
        return mealType;
    }

    private List<String> buildAdvice(BigDecimal calories, BigDecimal protein, BigDecimal fat,
                                     BigDecimal carbs, Map<String, Object> target) {
        List<String> advice = new ArrayList<String>();
        double calorieDiff = calories.doubleValue() - ((Number) target.get("calories")).doubleValue();
        if (Math.abs(calorieDiff) <= 100) advice.add("今日总热量接近目标，继续保持平衡膳食。");
        if (calorieDiff > 100) advice.add("今日热量高于目标，可减少高能量加餐并增加蔬菜摄入。");
        if (calorieDiff < -100) advice.add("今日热量低于目标，建议适当补充优质主食和蛋白质。");
        if (protein.doubleValue() < ((Number) target.get("protein")).doubleValue() * 0.8) advice.add("蛋白质摄入偏低，可补充鸡胸肉、鱼虾、鸡蛋或豆制品。");
        if (fat.doubleValue() > ((Number) target.get("fat")).doubleValue() * 1.2) advice.add("脂肪摄入偏高，建议减少油炸食物和坚果用量。");
        if (advice.isEmpty()) advice.add("营养结构基本合理，请结合当天训练情况调整碳水摄入。");
        return advice;
    }

    private Map<String, Object> nutritionMap(BigDecimal calories, BigDecimal protein,
                                             BigDecimal fat, BigDecimal carbs) {
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("calories", calories);
        result.put("protein", protein);
        result.put("fat", fat);
        result.put("carbs", carbs);
        return result;
    }

    private BigDecimal nvl(BigDecimal value) { return value == null ? BigDecimal.ZERO : value; }

    private BigDecimal round(double value) { return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP); }

    private double activityFactor(String level) {
        if ("久坐".equals(level)) return 1.2;
        if ("中度活动".equals(level)) return 1.55;
        if ("高度活动".equals(level)) return 1.725;
        if ("极高活动".equals(level)) return 1.9;
        return 1.375;
    }

    public void delete(Long userId, Long id) {
        dietRecordMapper.deleteById(requireOwnedRecord(userId, id).getId());
    }
}
