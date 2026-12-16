package com.gzgs.health.integration;

import com.gzgs.health.fitness.service.FitnessService;
import com.gzgs.health.recommendation.service.RecommendationService;
import com.gzgs.health.user.entity.CommunityPost;
import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.mapper.UserMapper;
import com.gzgs.health.user.service.CommunityService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Transactional
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
class CriticalFlowIntegrationTest {
    @Autowired private UserMapper userMapper;
    @Autowired private RecommendationService recommendationService;
    @Autowired private FitnessService fitnessService;
    @Autowired private CommunityService communityService;

    @Test
    void dailyRecommendationRunsThroughRealSpringAndMybatisChain() {
        User user = createUser("减脂");

        Map<String, Object> plan = recommendationService.dailyPlan(user.getId(), LocalDate.now());

        assertNotNull(plan.get("target"));
        assertNotNull(plan.get("dishes"));
        assertEqualsValue("RULE_FALLBACK", plan.get("selectionSource"));
        Map<?, ?> knowledge = (Map<?, ?>) plan.get("knowledge");
        assertNotNull(knowledge.get("rangeChecks"));
        assertEqualsValue("RULE_FALLBACK", knowledge.get("selectionSource"));
    }

    @Test
    void workoutSuggestionUsesSeededExerciseDictionaryAndExistingProfile() {
        User user = createUser("增肌");

        Map<String, Object> suggestion = fitnessService.suggestPlan(user.getId());

        assertEqualsValue("增肌", suggestion.get("fitnessGoal"));
        List<?> items = (List<?>) suggestion.get("items");
        assertFalse(items.isEmpty());
        assertTrue(((Number) suggestion.get("trainingDays")).intValue() >= 2);
        assertTrue(((Number) suggestion.get("recoveryDays")).intValue() >= 1);
    }

    @Test
    void communityPublishAuditAndCommentRunThroughRealDatabase() {
        User author = createUser("维持");
        CommunityPost post = communityService.create(author.getId(), "集成测试动态");
        assertEqualsValue("PENDING", post.getStatus());

        communityService.audit(post.getId(), "APPROVED", "集成测试通过");
        CommunityPost commented = communityService.addComment(post.getId(), author.getId(), "集成测试评论");
        assertEqualsValue("APPROVED", commented.getStatus());
        assertTrue(commented.getComments().contains("集成测试评论"));
        assertFalse(communityService.listForUser(author.getId()).isEmpty());
    }

    private User createUser(String goal) {
        User user = new User();
        user.setUsername("it_" + System.nanoTime());
        user.setPassword("not-used-in-service-test");
        user.setNickname("集成测试用户");
        user.setGender("未设置"); user.setAge(25); user.setHeight(BigDecimal.valueOf(175));
        user.setWeight(BigDecimal.valueOf(70)); user.setBodyFat(BigDecimal.ZERO);
        user.setActivityLevel("中度活动"); user.setFitnessGoal(goal);
        user.setDietaryPreferences("[\"清淡\"]"); user.setAllergies("[]");
        user.setFitnessPlan("[]"); user.setBodyMetricHistory("[]");
        user.setRole("USER"); user.setStatus(1);
        userMapper.insert(user);
        return user;
    }

    private static void assertEqualsValue(Object expected, Object actual) {
        org.junit.jupiter.api.Assertions.assertEquals(expected, actual);
    }
}
