package com.gzgs.health.recommendation.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.gzgs.health.diet.entity.FoodDictionary;
import com.gzgs.health.diet.mapper.DietRecordMapper;
import com.gzgs.health.diet.mapper.FoodDictionaryMapper;
import com.gzgs.health.diet.service.DietService;
import com.gzgs.health.fitness.mapper.FitnessRecordMapper;
import com.gzgs.health.recommendation.entity.FoodInteraction;
import com.gzgs.health.recommendation.entity.RecommendationRequests;
import com.gzgs.health.recommendation.mapper.RecommendationMapper;
import com.gzgs.health.recommendation.rag.KnowledgeBaseLoader;
import com.gzgs.health.recommendation.rag.LlmClient;
import com.gzgs.health.recommendation.rag.RagRecommendationService;
import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.entity.UserRequests;
import com.gzgs.health.user.mapper.UserMapper;
import com.gzgs.health.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 对话式推荐：用自然语言给出身高、体重、口味与忌口，服务端抽取档案并写回个人档案，
 * 再复用菜品级链路输出带食材克数的推荐；关键字段缺失时只提示补全，不调用方案链路。
 */
@ExtendWith(MockitoExtension.class)
class RecommendationChatServiceTest {
    private static final Long USER_ID = 7L;
    private static final LocalDate DATE = LocalDate.of(2026, 9, 22);

    @Mock private RecommendationMapper recommendationMapper;
    @Mock private FoodDictionaryMapper foodMapper;
    @Mock private DietRecordMapper dietRecordMapper;
    @Mock private FitnessRecordMapper fitnessRecordMapper;
    @Mock private UserMapper userMapper;
    @Mock private DietService dietService;
    @Mock private UserService userService;

    @Test
    void shouldAnswerWithDishPlanAndIngredientGramsWhenProfileComplete() {
        User user = profile("维持", 175, 70);
        when(userService.getRequiredUser(USER_ID)).thenReturn(user);
        stubPlan(user, baseFoods());

        Map<String, Object> result = chat("我口味清淡，今天想吃点清淡的菜", Boolean.TRUE);

        assertTrue(strings(result.get("missing")).isEmpty(), String.valueOf(result.get("missing")));
        assertEquals(Boolean.TRUE, result.get("planAvailable"));
        assertEquals(Boolean.TRUE, result.get("profileApplied"));
        assertEquals("本地模板（未配置大语言模型 API）", result.get("replySource"));

        List<Map<String, Object>> items = recommendations(result);
        assertTrue(items.size() >= 5, "应输出多道复合菜品：" + names(result));
        for (Map<String, Object> item : items) {
            String dishName = String.valueOf(item.get("dishName"));
            assertTrue(!dishName.isEmpty() && !"null".equals(dishName), "菜品应有名称：" + item);
            assertTrue(Arrays.asList("早餐", "午餐", "晚餐", "加餐").contains(String.valueOf(item.get("mealType"))),
                    "餐次取值应为四个餐次之一：" + item.get("mealType"));
            List<Map<String, Object>> ingredients = ingredients(item);
            assertFalse(ingredients.isEmpty(), dishName + " 应给出每种食材的克数");
            for (Map<String, Object> ingredient : ingredients) {
                assertTrue(((Number) ingredient.get("grams")).doubleValue() > 0,
                        dishName + " 的 " + ingredient.get("foodName") + " 克数应大于 0");
            }
            assertTrue(((Number) item.get("calories")).doubleValue() > 0, dishName + " 应有营养合计");
            assertNotNull(item.get("protein"), dishName + " 应带蛋白质合计");
            assertNotNull(item.get("fat"), dishName + " 应带脂肪合计");
            assertNotNull(item.get("carbs"), dishName + " 应带碳水合计");
            assertTrue(String.valueOf(item.get("reason")).length() > 0, dishName + " 应带推荐依据");
        }
        List<String> dishNames = names(result);
        assertEquals(dishNames.size(), new LinkedHashSet<String>(dishNames).size(), "同一道菜全天不应重复：" + dishNames);
        assertTrue(dishNames.contains("西红柿炒蛋"), "应推荐西红柿炒蛋这类复合菜品：" + dishNames);

        String reply = String.valueOf(result.get("reply"));
        assertTrue(reply.contains("已记录你的信息"), reply);
        assertEquals(!hits(result).isEmpty(), reply.contains("【1】"), "有知识片段时应标注出处：" + reply);

        Map<?, ?> oil = (Map<?, ?>) foodGroup(result).get("烹调油");
        assertNotNull(oil, "推荐亮点应包含全天烹调油区间");
        assertEquals(true, oil.get("within"), "全天烹调油应落在宝塔区间内：" + oil.get("value"));
    }

    @Test
    void shouldWriteExtractedProfileBeforeBuildingPlan() {
        User before = emptyUser();
        when(userService.getRequiredUser(USER_ID)).thenReturn(before);
        User saved = profile("减脂", 175, 78);
        stubPlan(saved, baseFoods());

        Map<String, Object> result = chat("我身高175，体重78，想减脂", Boolean.TRUE);

        ArgumentCaptor<UserRequests.ProfileRequest> captor = ArgumentCaptor.forClass(UserRequests.ProfileRequest.class);
        verify(userService).updateProfile(eq(USER_ID), captor.capture());
        UserRequests.ProfileRequest written = captor.getValue();
        assertEquals(175.0, written.getHeight().doubleValue(), 0.001);
        assertEquals(78.0, written.getWeight().doubleValue(), 0.001);
        assertEquals("减脂", written.getFitnessGoal());
        assertNull(written.getGender(), "消息里没提到的字段不应写空值覆盖原档案");
        assertNull(written.getActivityLevel(), "消息里没提到的字段不应写空值覆盖原档案");

        assertEquals(Boolean.TRUE, result.get("profileApplied"));
        assertEquals(Boolean.TRUE, result.get("planAvailable"));
        assertEquals("减脂", collected(result).get("fitnessGoal"));
        assertEquals("175.0", String.valueOf(collected(result).get("height")));
        assertTrue(String.valueOf(result.get("reply")).contains("BMI"), String.valueOf(result.get("reply")));
    }

    @Test
    void shouldAskForMissingFieldsWithoutBuildingPlan() {
        User user = emptyUser();
        when(userService.getRequiredUser(USER_ID)).thenReturn(user);

        Map<String, Object> result = chat("身高175，体重70", Boolean.TRUE);

        assertEquals(Arrays.asList("fitnessGoal"), strings(result.get("missing")));
        assertEquals(Boolean.FALSE, result.get("planAvailable"));
        assertNull(result.get("plan"), "关键字段不齐时不应生成方案");
        assertTrue(recommendations(result).isEmpty(), "关键字段不齐时不应返回菜品");
        String reply = String.valueOf(result.get("reply"));
        assertTrue(reply.contains("还需要补充"), reply);
        assertTrue(reply.contains("健身目标"), reply);
    }

    @Test
    void shouldDropDishesContainingAllergenIngredients() {
        User user = profile("维持", 175, 70);
        user.setAllergies("[\"虾\"]");
        when(userService.getRequiredUser(USER_ID)).thenReturn(user);
        List<FoodDictionary> foods = new ArrayList<FoodDictionary>(baseFoods());
        foods.add(food(18L, "虾仁", "蛋白质", "鲜香", 93, 18.6, 0.8, 2.8, 0));
        stubPlan(user, foods);

        Map<String, Object> result = chat("口味清淡，忌口虾", Boolean.TRUE);

        assertTrue(collected(result).get("allergies").toString().contains("虾"),
                String.valueOf(collected(result).get("allergies")));
        boolean excluded = false;
        for (Map<String, Object> record : adjustments(result)) {
            if ("剔除".equals(record.get("action")) && "蒜蓉虾仁".equals(record.get("foodName"))) {
                excluded = true;
            }
        }
        assertTrue(excluded, "配方含忌口食材的整道菜应被剔除：" + adjustments(result));
        assertFalse(names(result).contains("蒜蓉虾仁"), String.valueOf(names(result)));
    }

    private Map<String, Object> chat(String message, Boolean applyProfile) {
        RagRecommendationService rag = new RagRecommendationService(foodMapper, new KnowledgeBaseLoader(), offlineLlm());
        RecommendationService recommendation = new RecommendationService(recommendationMapper, foodMapper,
                dietRecordMapper, fitnessRecordMapper, userMapper, dietService, rag);
        RecommendationChatService chatService =
                new RecommendationChatService(userService, recommendation, rag, offlineLlm());
        RecommendationRequests.ChatRequest request = new RecommendationRequests.ChatRequest();
        request.setMessage(message);
        request.setDate(DATE);
        request.setApplyProfile(applyProfile);
        return chatService.chat(USER_ID, request);
    }

    private void stubPlan(User user, List<FoodDictionary> foods) {
        when(userMapper.selectById(USER_ID)).thenReturn(user);
        when(dietService.calculateTarget(USER_ID, DATE)).thenReturn(target());
        when(recommendationMapper.selectInteractions()).thenReturn(new ArrayList<FoodInteraction>());
        when(foodMapper.selectList(any(Wrapper.class))).thenReturn(foods);
    }

    private LlmClient offlineLlm() {
        return new LlmClient("", "", "", 1000);
    }

    private User emptyUser() {
        User user = new User();
        user.setId(USER_ID);
        user.setDietaryPreferences("[]");
        user.setAllergies("[]");
        user.setBodyMetricHistory("[]");
        return user;
    }

    private User profile(String goal, double height, double weight) {
        User user = emptyUser();
        user.setFitnessGoal(goal);
        user.setHeight(BigDecimal.valueOf(height));
        user.setWeight(BigDecimal.valueOf(weight));
        return user;
    }

    private Map<String, Object> target() {
        Map<String, Object> target = new HashMap<String, Object>();
        target.put("calories", BigDecimal.valueOf(1800));
        target.put("protein", BigDecimal.valueOf(112.5));
        target.put("fat", BigDecimal.valueOf(50));
        target.put("carbs", BigDecimal.valueOf(225));
        return target;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> planOf(Map<String, Object> result) {
        return (Map<String, Object>) result.get("plan");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> collected(Map<String, Object> result) {
        return (Map<String, Object>) result.get("collected");
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> recommendations(Map<String, Object> result) {
        return (List<Map<String, Object>>) result.get("recommendations");
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> hits(Map<String, Object> result) {
        return (List<Map<String, Object>>) result.get("knowledge");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> foodGroup(Map<String, Object> result) {
        Map<String, Object> highlights = (Map<String, Object>) result.get("highlights");
        return (Map<String, Object>) highlights.get("foodGroup");
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> ingredients(Map<String, Object> item) {
        return (List<Map<String, Object>>) item.get("ingredients");
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> adjustments(Map<String, Object> result) {
        Map<String, Object> plan = planOf(result);
        if (plan == null) {
            return new ArrayList<Map<String, Object>>();
        }
        Map<String, Object> planKnowledge = (Map<String, Object>) plan.get("knowledge");
        if (planKnowledge == null) {
            return new ArrayList<Map<String, Object>>();
        }
        Object value = planKnowledge.get("candidateAdjustments");
        return value instanceof List ? (List<Map<String, Object>>) value : new ArrayList<Map<String, Object>>();
    }

    private List<String> names(Map<String, Object> result) {
        List<String> names = new ArrayList<String>();
        for (Map<String, Object> item : recommendations(result)) {
            names.add(String.valueOf(item.get("dishName")));
        }
        return names;
    }

    @SuppressWarnings("unchecked")
    private List<String> strings(Object value) {
        return value instanceof List ? (List<String>) value : new ArrayList<String>();
    }

    private List<FoodDictionary> baseFoods() {
        List<FoodDictionary> foods = new ArrayList<FoodDictionary>();
        foods.add(food(1L, "粳米", "主食", "清淡", 347, 7.5, 0.7, 78.1, 0.7));
        foods.add(food(2L, "小米", "主食", "清淡", 361, 9, 3.1, 75.1, 1.6));
        foods.add(food(3L, "韭菜", "蔬菜", "辛香", 25, 2.4, 0.4, 4.5, 0));
        foods.add(food(4L, "鸡蛋", "蛋白质", "清淡", 139, 13.1, 8.6, 2.4, 0));
        foods.add(food(5L, "豆油", "油脂", "香", 899, 0, 99.9, 0, 0));
        foods.add(food(6L, "酸奶", "乳制品", "酸甜", 70, 3.2, 1.9, 10, 0));
        foods.add(food(7L, "苹果", "水果", "甜", 53, 0.4, 0.2, 13.7, 1.7));
        foods.add(food(8L, "草莓", "水果", "甜", 32, 1, 0.2, 7.1, 1.1));
        foods.add(food(9L, "西兰花", "蔬菜", "清淡", 27, 3.5, 0.6, 3.7, 0));
        foods.add(food(10L, "大蒜（白皮）", "蔬菜", "辛香", 128, 4.5, 0.2, 27.6, 1.1));
        foods.add(food(11L, "橄榄油", "油脂", "香", 899, 0, 99.9, 0, 0));
        foods.add(food(12L, "番茄", "蔬菜", "酸甜", 15, 0.9, 0.2, 3.3, 0));
        foods.add(food(13L, "芝麻油", "油脂", "香", 898, 0, 99.7, 0.2, 0));
        foods.add(food(14L, "鳕鱼", "蛋白质", "鲜香", 88, 20.4, 0.5, 0.5, 0));
        return foods;
    }

    private FoodDictionary food(Long id, String name, String category, String taste, double calories,
                                double protein, double fat, double carbs, double fiber) {
        FoodDictionary food = new FoodDictionary();
        food.setId(id);
        food.setName(name);
        food.setCategory(category);
        food.setCuisine("中式");
        food.setTaste(taste);
        food.setUnit("100克");
        food.setSuitableGoals("[\"增肌\",\"减脂\",\"维持\"]");
        food.setCalories(BigDecimal.valueOf(calories));
        food.setProtein(BigDecimal.valueOf(protein));
        food.setFat(BigDecimal.valueOf(fat));
        food.setCarbs(BigDecimal.valueOf(carbs));
        food.setFiber(BigDecimal.valueOf(fiber));
        food.setStatus(1);
        food.setIsTemplate(0);
        return food;
    }
}
