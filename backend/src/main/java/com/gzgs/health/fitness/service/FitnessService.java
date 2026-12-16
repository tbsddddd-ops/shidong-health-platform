package com.gzgs.health.fitness.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.gzgs.health.common.BusinessException;
import com.gzgs.health.common.JsonUtils;
import com.gzgs.health.fitness.entity.ExerciseDictionary;
import com.gzgs.health.fitness.entity.FitnessRecord;
import com.gzgs.health.fitness.entity.FitnessRequests;
import com.gzgs.health.fitness.mapper.ExerciseDictionaryMapper;
import com.gzgs.health.fitness.mapper.FitnessRecordMapper;
import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.mapper.UserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class FitnessService {
    private static final int MAX_EXERCISE_RESULTS = 200;
    private static final int MAX_RECORD_RESULTS = 500;

    private final ExerciseDictionaryMapper exerciseMapper;
    private final FitnessRecordMapper fitnessRecordMapper;
    private final UserMapper userMapper;

    public FitnessService(ExerciseDictionaryMapper exerciseMapper, FitnessRecordMapper fitnessRecordMapper,
                          UserMapper userMapper) {
        this.exerciseMapper = exerciseMapper;
        this.fitnessRecordMapper = fitnessRecordMapper;
        this.userMapper = userMapper;
    }

    public List<ExerciseDictionary> exercises(String keyword) {
        LambdaQueryWrapper<ExerciseDictionary> wrapper = new LambdaQueryWrapper<ExerciseDictionary>()
                .eq(ExerciseDictionary::getStatus, 1).orderByAsc(ExerciseDictionary::getType).orderByAsc(ExerciseDictionary::getName)
                .last("LIMIT " + MAX_EXERCISE_RESULTS);
        if (keyword != null && !keyword.trim().isEmpty()) wrapper.like(ExerciseDictionary::getName, keyword.trim());
        return exerciseMapper.selectList(wrapper);
    }

    public List<FitnessRequests.PlanItem> getPlan(Long userId) {
        User user = requireUser(userId);
        return JsonUtils.read(user.getFitnessPlan(), new TypeReference<List<FitnessRequests.PlanItem>>() { },
                new ArrayList<FitnessRequests.PlanItem>());
    }

    @Transactional
    public List<FitnessRequests.PlanItem> updatePlan(Long userId, FitnessRequests.PlanRequest request) {
        User user = requireUser(userId);
        List<FitnessRequests.PlanItem> items = request.getItems() == null
                ? new ArrayList<FitnessRequests.PlanItem>() : request.getItems();
        for (FitnessRequests.PlanItem item : items) {
            ExerciseDictionary exercise = item.getExerciseId() == null ? null : exerciseMapper.selectById(item.getExerciseId());
            if (exercise == null) throw new BusinessException("健身计划中的运动不存在");
            item.setExerciseName(exercise.getName());
            if (item.getIntensityLevel() == null) item.setIntensityLevel(exercise.getIntensityLevel());
        }
        user.setFitnessPlan(JsonUtils.toJson(items));
        userMapper.updateById(user);
        return items;
    }

    public List<FitnessRecord> records(Long userId, LocalDate start, LocalDate end) {
        return fitnessRecordMapper.selectList(new LambdaQueryWrapper<FitnessRecord>()
                .eq(FitnessRecord::getUserId, userId)
                .ge(start != null, FitnessRecord::getRecordDate, start)
                .le(end != null, FitnessRecord::getRecordDate, end)
                .orderByDesc(FitnessRecord::getRecordDate).orderByDesc(FitnessRecord::getCreatedAt)
                .last("LIMIT " + MAX_RECORD_RESULTS));
    }

    public List<Map<String, Object>> recordViews(List<FitnessRecord> records) {
        List<Map<String, Object>> views = new ArrayList<Map<String, Object>>();
        for (FitnessRecord record : records) views.add(recordView(record));
        return views;
    }

    public Map<String, Object> recordView(FitnessRecord record) {
        Map<String, Object> view = new LinkedHashMap<String, Object>();
        view.put("id", record.getId());
        view.put("userId", record.getUserId());
        view.put("exerciseId", record.getExerciseId());
        view.put("exerciseName", record.getExerciseName());
        view.put("durationMinutes", record.getDurationMinutes());
        view.put("intensityLevel", record.getIntensityLevel());
        view.put("caloriesBurned", record.getCaloriesBurned());
        view.put("rpe", record.getRpe());
        view.put("muscleSoreness", record.getMuscleSoreness());
        view.put("sleepHours", record.getSleepHours());
        view.put("emotionTags", JsonUtils.toStringList(record.getEmotionTags(), new ArrayList<String>()));
        view.put("recordDate", record.getRecordDate());
        view.put("isRecoveryDay", record.getIsRecoveryDay());
        view.put("remark", record.getRemark());
        view.put("createdAt", record.getCreatedAt());
        view.put("updatedAt", record.getUpdatedAt());
        return view;
    }

    @Transactional
    public Map<String, Object> add(Long userId, FitnessRequests.RecordRequest request) {
        ExerciseDictionary exercise = requireExercise(request.getExerciseId());
        FitnessRecord record = new FitnessRecord();
        record.setUserId(userId);
        record.setExerciseId(exercise.getId());
        record.setExerciseName(exercise.getName());
        record.setDurationMinutes(requireDuration(request.getDurationMinutes()));
        record.setIntensityLevel(requireScale(request.getIntensityLevel(), "运动强度"));
        record.setRpe(requireScale(request.getRpe(), "RPE"));
        record.setMuscleSoreness(requireScale(request.getMuscleSoreness(), "肌肉酸痛程度"));
        record.setSleepHours(requireSleep(request.getSleepHours()));
        record.setEmotionTags(JsonUtils.toJson(request.getEmotionTags()));
        record.setRecordDate(request.getRecordDate() == null ? LocalDate.now() : request.getRecordDate());
        record.setIsRecoveryDay(Boolean.TRUE.equals(request.getRecoveryDay()) ? 1 : 0);
        record.setRemark(request.getRemark());
        record.setPlanSnapshot(planSnapshot(userId, record));
        record.setCaloriesBurned(calculateCalories(userId, exercise, record));
        fitnessRecordMapper.insert(record);
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("record", recordView(record));
        result.put("adjustment", adjustment(userId));
        result.put("nutritionReminder", record.getIsRecoveryDay() == 1 ? null
                : "训练完成后请及时补充蛋白质和适量碳水，并在30-60分钟内完成练后营养补充。");
        return result;
    }

    @Transactional
    public FitnessRecord update(Long userId, Long id, FitnessRequests.UpdateRequest request) {
        FitnessRecord record = requireOwnedRecord(userId, id);
        ExerciseDictionary exercise = requireExercise(record.getExerciseId());
        if (request.getDurationMinutes() != null) record.setDurationMinutes(requireDuration(request.getDurationMinutes()));
        if (request.getIntensityLevel() != null) record.setIntensityLevel(requireScale(request.getIntensityLevel(), "运动强度"));
        if (request.getRpe() != null) record.setRpe(requireScale(request.getRpe(), "RPE"));
        if (request.getMuscleSoreness() != null) record.setMuscleSoreness(requireScale(request.getMuscleSoreness(), "肌肉酸痛程度"));
        if (request.getSleepHours() != null) record.setSleepHours(requireSleep(request.getSleepHours()));
        if (request.getEmotionTags() != null) record.setEmotionTags(JsonUtils.toJson(request.getEmotionTags()));
        if (request.getRecordDate() != null) record.setRecordDate(request.getRecordDate());
        if (request.getRecoveryDay() != null) record.setIsRecoveryDay(request.getRecoveryDay() ? 1 : 0);
        if (request.getRemark() != null) record.setRemark(request.getRemark());
        record.setPlanSnapshot(planSnapshot(userId, record));
        record.setCaloriesBurned(calculateCalories(userId, exercise, record));
        fitnessRecordMapper.updateById(record);
        return record;
    }

    public Map<String, Object> adjustment(Long userId) {
        LocalDate end = LocalDate.now();
        List<FitnessRecord> records = records(userId, end.minusDays(9), end);
        Map<LocalDate, Boolean> fatigueByDate = new LinkedHashMap<LocalDate, Boolean>();
        for (FitnessRecord record : records) {
            List<String> tags = JsonUtils.toStringList(record.getEmotionTags(), new ArrayList<String>());
            boolean tired = tags.contains("疲惫") || tags.contains("工作疲惫");
            Boolean current = fatigueByDate.get(record.getRecordDate());
            fatigueByDate.put(record.getRecordDate(), tired || Boolean.TRUE.equals(current));
        }
        List<LocalDate> dates = new ArrayList<LocalDate>(fatigueByDate.keySet());
        dates.sort(LocalDate::compareTo);
        int consecutive = 0;
        LocalDate previous = null;
        for (LocalDate date : dates) {
            if (Boolean.TRUE.equals(fatigueByDate.get(date))) {
                consecutive = previous != null && previous.plusDays(1).equals(date) ? consecutive + 1 : 1;
                if (consecutive >= 3) break;
            } else {
                consecutive = 0;
            }
            previous = date;
        }
        boolean needsAdjustment = consecutive >= 3;
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("needsAdjustment", needsAdjustment);
        result.put("intensityReduction", needsAdjustment ? 1 : 0);
        result.put("additionalRecoveryDays", needsAdjustment ? 1 : 0);
        result.put("message", needsAdjustment
                ? "检测到连续3天疲惫，建议下周训练强度下调1级并增加1个主动恢复日。"
                : "当前恢复反馈未触发训练强度调整。");
        return result;
    }

    /** 按目标、活动水平和恢复反馈生成可预览的每周方案；保存仍复用现有计划接口。 */
    public Map<String, Object> suggestPlan(Long userId) {
        User user = requireUser(userId);
        String goal = validGoal(user.getFitnessGoal());
        String activity = validActivity(user.getActivityLevel());
        List<ExerciseDictionary> allExercises = exercises("");
        if (allExercises.isEmpty()) throw new BusinessException("运动项目尚未初始化");

        Map<String, Object> adjustment = adjustment(userId);
        List<Map<String, Object>> summary = dailySummary(userId, LocalDate.now().minusDays(6), LocalDate.now());
        double recovery = summary.isEmpty() ? 100 : value(summary.get(summary.size() - 1).get("recoveryScore"));
        boolean needsAdjustment = Boolean.TRUE.equals(adjustment.get("needsAdjustment")) || recovery < 50;
        int intensityReduction = needsAdjustment ? 1 : 0;

        int[] frequency = frequency(activity, needsAdjustment);
        List<Integer> trainingDays = trainingDays(frequency[0]);
        List<Integer> recoveryDays = recoveryDays(trainingDays, frequency[1]);
        List<String> trainingTypes = trainingTypes(goal, trainingDays.size());
        Set<Long> used = new HashSet<Long>();
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        for (int index = 0; index < trainingDays.size(); index++) {
            String type = trainingTypes.get(index);
            ExerciseDictionary exercise = chooseExercise(allExercises, goal, type, activity, used);
            items.add(suggestionItem(exercise, trainingDays.get(index), type, goal, activity, intensityReduction));
        }
        for (Integer day : recoveryDays) {
            ExerciseDictionary exercise = chooseExercise(allExercises, goal, "恢复", activity, used);
            items.add(suggestionItem(exercise, day, "恢复", goal, activity, 0));
        }
        items.sort((left, right) -> Integer.compare((Integer) left.get("dayIndex"), (Integer) right.get("dayIndex")));
        for (Map<String, Object> item : items) item.remove("dayIndex");

        List<String> notes = new ArrayList<String>();
        notes.add("训练日与恢复日已错开，避免连续高负荷。");
        if (needsAdjustment) {
            notes.add("近期恢复评分偏低或出现连续疲惫，训练强度已下调1级并增加主动恢复。");
        }
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("fitnessGoal", goal);
        result.put("activityLevel", activity);
        result.put("strategy", strategy(goal));
        result.put("trainingDays", trainingDays.size());
        result.put("recoveryDays", recoveryDays.size());
        result.put("adjusted", needsAdjustment);
        result.put("items", items);
        result.put("safetyNotes", notes);
        return result;
    }

    private int[] frequency(String activity, boolean needsAdjustment) {
        int training;
        int recovery;
        if ("久坐".equals(activity)) { training = 2; recovery = 1; }
        else if ("轻度活动".equals(activity)) { training = 3; recovery = 1; }
        else if ("中度活动".equals(activity)) { training = 4; recovery = 1; }
        else if ("高度活动".equals(activity)) { training = 5; recovery = 1; }
        else { training = 5; recovery = 2; }
        if (needsAdjustment && recovery < 2) recovery++;
        return new int[]{training, recovery};
    }

    private List<Integer> trainingDays(int count) {
        int[][] schedules = {{1, 3}, {0, 2, 4}, {0, 1, 3, 5}, {0, 1, 3, 4, 5}};
        int[] schedule = schedules[Math.max(0, Math.min(schedules.length - 1, count - 2))];
        List<Integer> result = new ArrayList<Integer>();
        for (int day : schedule) result.add(day);
        return result;
    }

    private List<Integer> recoveryDays(List<Integer> trainingDays, int count) {
        int[] priority = {6, 2, 5, 1, 4, 0, 3};
        List<Integer> result = new ArrayList<Integer>();
        for (int day : priority) {
            if (trainingDays.contains(day) || result.contains(day)) continue;
            result.add(day);
            if (result.size() == count) break;
        }
        return result;
    }

    private List<String> trainingTypes(String goal, int count) {
        String[] types;
        if ("增肌".equals(goal)) types = new String[]{"力量", "力量", "有氧", "力量", "柔韧"};
        else if ("减脂".equals(goal)) types = new String[]{"力量", "有氧", "力量", "有氧", "柔韧"};
        else types = new String[]{"力量", "有氧", "柔韧", "有氧", "力量"};
        List<String> result = new ArrayList<String>();
        for (int index = 0; index < Math.min(count, types.length); index++) result.add(types[index]);
        return result;
    }

    private ExerciseDictionary chooseExercise(List<ExerciseDictionary> all, String goal, String type,
                                              String activity, Set<Long> used) {
        int target = "久坐".equals(activity) || "轻度活动".equals(activity) ? 2
                : "中度活动".equals(activity) ? 3 : 4;
        if ("恢复".equals(type)) target = 1;
        ExerciseDictionary best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (ExerciseDictionary exercise : all) {
            if (exercise.getId() == null || used.contains(exercise.getId())) continue;
            boolean recoveryCandidate = "恢复".equals(type)
                    && ("恢复".equals(exercise.getType()) || "柔韧".equals(exercise.getType()));
            if (!recoveryCandidate && !type.equals(exercise.getType())) continue;
            List<String> goals = JsonUtils.toStringList(exercise.getSuitableGoals(), new ArrayList<String>());
            if (!goals.contains(goal)) continue;
            int intensity = exercise.getIntensityLevel() == null ? 1 : exercise.getIntensityLevel();
            if ("恢复".equals(type) && intensity > 2) continue;
            int distance = Math.abs(intensity - target);
            if (best == null || distance < bestDistance) {
                best = exercise;
                bestDistance = distance;
            }
        }
        if (best == null) throw new BusinessException("缺少适合" + goal + "目标的" + type + "运动");
        used.add(best.getId());
        return best;
    }

    private Map<String, Object> suggestionItem(ExerciseDictionary exercise, int dayIndex, String type,
                                               String goal, String activity, int reduction) {
        String[] weekdays = {"星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日"};
        int intensity = exercise.getIntensityLevel() == null ? 1 : exercise.getIntensityLevel();
        intensity = Math.max(1, intensity - reduction);
        Map<String, Object> item = new LinkedHashMap<String, Object>();
        item.put("dayIndex", dayIndex);
        item.put("exerciseId", exercise.getId());
        item.put("exerciseName", exercise.getName());
        item.put("type", type);
        item.put("dayOfWeek", weekdays[dayIndex]);
        item.put("durationMinutes", "恢复".equals(type) ? 30 : "柔韧".equals(type) ? 30 : "有氧".equals(type) ? 45 : 60);
        item.put("intensityLevel", intensity);
        item.put("reason", "匹配" + goal + "目标与" + activity + "水平，安排" + type + "训练");
        return item;
    }

    private String strategy(String goal) {
        if ("增肌".equals(goal)) return "以力量训练为主，搭配有氧和柔韧恢复，保证训练间隔。";
        if ("减脂".equals(goal)) return "力量与有氧交替，兼顾能量消耗和肌肉维持。";
        return "力量、有氧和柔韧训练均衡安排，维持稳定活动量。";
    }

    private String validGoal(String value) {
        return "增肌".equals(value) || "减脂".equals(value) || "维持".equals(value) ? value : "维持";
    }

    private String validActivity(String value) {
        return "久坐".equals(value) || "轻度活动".equals(value) || "中度活动".equals(value)
                || "高度活动".equals(value) || "极高活动".equals(value) ? value : "轻度活动";
    }

    public List<Map<String, Object>> dailySummary(Long userId, LocalDate start, LocalDate end) {
        List<FitnessRecord> records = records(userId, start, end);
        Map<LocalDate, List<FitnessRecord>> grouped = new LinkedHashMap<LocalDate, List<FitnessRecord>>();
        for (FitnessRecord record : records) {
            if (!grouped.containsKey(record.getRecordDate())) grouped.put(record.getRecordDate(), new ArrayList<FitnessRecord>());
            grouped.get(record.getRecordDate()).add(record);
        }
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        for (Map.Entry<LocalDate, List<FitnessRecord>> entry : grouped.entrySet()) {
            BigDecimal burned = BigDecimal.ZERO;
            int load = 0;
            int rpe = 0;
            int soreness = 0;
            BigDecimal sleep = BigDecimal.ZERO;
            int count = 0;
            for (FitnessRecord record : entry.getValue()) {
                burned = burned.add(record.getCaloriesBurned() == null ? BigDecimal.ZERO : record.getCaloriesBurned());
                load += (record.getDurationMinutes() == null ? 0 : record.getDurationMinutes())
                        * (record.getIntensityLevel() == null ? 1 : record.getIntensityLevel());
                rpe += record.getRpe() == null ? 0 : record.getRpe();
                soreness += record.getMuscleSoreness() == null ? 0 : record.getMuscleSoreness();
                sleep = sleep.add(record.getSleepHours() == null ? BigDecimal.ZERO : record.getSleepHours());
                count++;
            }
            double avgRpe = count == 0 ? 0 : (double) rpe / count;
            double avgSoreness = count == 0 ? 0 : (double) soreness / count;
            double avgSleep = count == 0 ? 0 : sleep.doubleValue() / count;
            double recovery = 100 - avgRpe * 8 - avgSoreness * 8 + (avgSleep - 7) * 5;
            recovery = Math.max(0, Math.min(100, recovery));
            Map<String, Object> day = new LinkedHashMap<String, Object>();
            day.put("date", entry.getKey());
            day.put("caloriesBurned", burned);
            day.put("trainingLoad", load);
            day.put("recoveryScore", BigDecimal.valueOf(recovery).setScale(1, RoundingMode.HALF_UP));
            day.put("sleepHours", BigDecimal.valueOf(avgSleep).setScale(1, RoundingMode.HALF_UP));
            result.add(day);
        }
        return result;
    }

    public void delete(Long userId, Long id) {
        fitnessRecordMapper.deleteById(requireOwnedRecord(userId, id).getId());
    }

    private BigDecimal calculateCalories(Long userId, ExerciseDictionary exercise, FitnessRecord record) {
        User user = requireUser(userId);
        double weight = user.getWeight() == null || user.getWeight().doubleValue() <= 0
                ? 60 : user.getWeight().doubleValue();
        double calories = exercise.getMetValue().doubleValue() * 3.5 * weight / 200
                * record.getDurationMinutes();
        return BigDecimal.valueOf(calories).setScale(2, RoundingMode.HALF_UP);
    }

    private String planSnapshot(Long userId, FitnessRecord record) {
        List<FitnessRequests.PlanItem> plan = getPlan(userId);
        List<FitnessRequests.PlanItem> matched = new ArrayList<FitnessRequests.PlanItem>();
        String weekday = "星期" + new String[]{"一", "二", "三", "四", "五", "六", "日"}[record.getRecordDate().getDayOfWeek().getValue() - 1];
        for (FitnessRequests.PlanItem item : plan) {
            if (item.getDayOfWeek() == null || item.getDayOfWeek().isEmpty() || item.getDayOfWeek().equals(weekday)
                    || item.getExerciseId().equals(record.getExerciseId())) {
                matched.add(item);
            }
        }
        return JsonUtils.toJson(matched);
    }

    private ExerciseDictionary requireExercise(Long exerciseId) {
        ExerciseDictionary exercise = exerciseId == null ? null : exerciseMapper.selectById(exerciseId);
        if (exercise == null || exercise.getStatus() == null || exercise.getStatus() != 1) throw new BusinessException("运动项目不存在");
        return exercise;
    }

    private FitnessRecord requireOwnedRecord(Long userId, Long id) {
        FitnessRecord record = fitnessRecordMapper.selectById(id);
        if (record == null || !record.getUserId().equals(userId)) throw new BusinessException(404, "健身记录不存在");
        return record;
    }

    private User requireUser(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) throw new BusinessException(404, "用户不存在");
        return user;
    }

    private Integer requireDuration(Integer duration) {
        if (duration == null || duration <= 0 || duration > 600) throw new BusinessException("运动时长必须在1-600分钟之间");
        return duration;
    }

    private Integer requireScale(Integer value, String field) {
        if (value == null || value < 1 || value > 5) throw new BusinessException(field + "必须在1-5之间");
        return value;
    }

    private BigDecimal requireSleep(BigDecimal sleepHours) {
        if (sleepHours == null || sleepHours.doubleValue() < 0 || sleepHours.doubleValue() > 24) throw new BusinessException("睡眠时长必须在0-24小时之间");
        return sleepHours;
    }

    private static double value(Object number) {
        if (number instanceof Number) return ((Number) number).doubleValue();
        try {
            return Double.parseDouble(String.valueOf(number));
        } catch (Exception exception) {
            return 0;
        }
    }
}
