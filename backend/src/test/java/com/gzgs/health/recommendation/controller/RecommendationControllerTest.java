package com.gzgs.health.recommendation.controller;

import com.gzgs.health.common.GlobalExceptionHandler;
import com.gzgs.health.recommendation.rag.RagRecommendationService;
import com.gzgs.health.recommendation.service.RecommendationChatService;
import com.gzgs.health.recommendation.service.RecommendationService;
import com.gzgs.health.security.UserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class RecommendationControllerTest {
    @Mock private RecommendationService recommendationService;
    @Mock private RagRecommendationService ragRecommendationService;
    @Mock private RecommendationChatService recommendationChatService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new RecommendationController(recommendationService,
                        ragRecommendationService, recommendationChatService))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        UserContext.set(7L, "USER");
    }

    @AfterEach
    void tearDown() { UserContext.clear(); }

    @Test
    void exposesSelectionSourceInDailyPlan() throws Exception {
        Map<String, Object> plan = new LinkedHashMap<String, Object>();
        plan.put("selectionSource", "RULE_FALLBACK");
        Map<String, Object> knowledge = new LinkedHashMap<String, Object>();
        knowledge.put("selectionSource", "RULE_FALLBACK");
        plan.put("knowledge", knowledge);
        when(recommendationService.dailyPlan(7L, LocalDate.of(2026, 12, 14))).thenReturn(plan);

        mockMvc.perform(get("/api/recommendation/daily").param("date", "2026-12-14"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.selectionSource").value("RULE_FALLBACK"))
                .andExpect(jsonPath("$.data.knowledge.selectionSource").value("RULE_FALLBACK"));
    }

    @Test
    void rejectsBlankChatMessage() throws Exception {
        mockMvc.perform(post("/api/recommendation/chat").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"   \",\"applyProfile\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }
}
