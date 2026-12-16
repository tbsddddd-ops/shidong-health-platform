package com.gzgs.health.recommendation.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 固定、匿名、可复现的离线评测案例；ID与分层顺序不得在最终门禁中重排。 */
public final class GoldBenchmarkCases {
    private GoldBenchmarkCases() {
    }

    public static List<DietCase> dietCases() {
        List<DietCase> cases = new ArrayList<DietCase>();
        String[] goals = {"增肌", "减脂", "维持"};
        int id = 1;
        for (int repetition = 0; repetition < 10; repetition++) {
            for (String goal : goals) {
                for (int warm = 0; warm < 2; warm++) {
                    for (int trainingDay = 0; trainingDay < 2; trainingDay++) {
                        for (int variant = 0; variant < 2; variant++) {
                            String preference = variant == 0 ? "清淡" : "鲜香";
                            List<String> allergies = variant == 0
                                    ? new ArrayList<String>() : new ArrayList<String>(Arrays.asList("鸡蛋"));
                            double calories = "增肌".equals(goal) ? 2200 : "减脂".equals(goal) ? 1700 : 1900;
                            double protein = "增肌".equals(goal) ? 150 : "减脂".equals(goal) ? 120 : 100;
                            double fat = "增肌".equals(goal) ? 61 : "减脂".equals(goal) ? 47 : 53;
                            double carbs = "增肌".equals(goal) ? 275 : "减脂".equals(goal) ? 192 : 238;
                            cases.add(new DietCase(id++, goal, warm == 1, trainingDay == 1, preference,
                                    allergies, calories, protein, fat, carbs));
                        }
                    }
                }
            }
        }
        return cases;
    }

    public static List<WorkoutCase> workoutCases() {
        List<WorkoutCase> cases = new ArrayList<WorkoutCase>();
        String[] goals = {"增肌", "减脂", "维持"};
        String[] activities = {"久坐", "轻度活动", "中度活动", "高度活动", "极高活动"};
        int id = 1;
        for (int repetition = 0; repetition < 4; repetition++) {
            for (String goal : goals) {
                for (String activity : activities) {
                    for (int fatigued = 0; fatigued < 2; fatigued++) {
                        cases.add(new WorkoutCase(id++, goal, activity, fatigued == 1));
                    }
                }
            }
        }
        return cases;
    }

    public static List<DietCase> dietReviewSample() {
        List<DietCase> all = dietCases();
        return new ArrayList<DietCase>(all.subList(0, 24));
    }

    public static List<WorkoutCase> workoutReviewSample() {
        List<WorkoutCase> all = workoutCases();
        List<WorkoutCase> sample = new ArrayList<WorkoutCase>();
        List<String> covered = new ArrayList<String>();
        for (WorkoutCase item : all) {
            if (!"久坐".equals(item.activity) && !"极高活动".equals(item.activity)) continue;
            String key = item.goal + "|" + item.activity + "|" + item.fatigued;
            if (covered.contains(key)) continue;
            covered.add(key);
            sample.add(item);
            if (sample.size() == 12) break;
        }
        return sample;
    }

    public static final class DietCase {
        public final int id;
        public final String goal;
        public final boolean warmStart;
        public final boolean trainingDay;
        public final String preference;
        public final List<String> allergies;
        public final double calories;
        public final double protein;
        public final double fat;
        public final double carbs;
        public final List<String> requiredDishTypes = Arrays.asList("主食", "荤菜", "素菜", "加餐");

        DietCase(int id, String goal, boolean warmStart, boolean trainingDay, String preference,
                 List<String> allergies, double calories, double protein, double fat, double carbs) {
            this.id = id;
            this.goal = goal;
            this.warmStart = warmStart;
            this.trainingDay = trainingDay;
            this.preference = preference;
            this.allergies = allergies;
            this.calories = calories;
            this.protein = protein;
            this.fat = fat;
            this.carbs = carbs;
        }
    }

    public static final class WorkoutCase {
        public final int id;
        public final String goal;
        public final String activity;
        public final boolean fatigued;

        WorkoutCase(int id, String goal, String activity, boolean fatigued) {
            this.id = id;
            this.goal = goal;
            this.activity = activity;
            this.fatigued = fatigued;
        }
    }
}
