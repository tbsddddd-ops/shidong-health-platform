package com.gzgs.health.fitness.controller;

import com.gzgs.health.common.GlobalExceptionHandler;
import com.gzgs.health.fitness.service.FitnessService;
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

import java.util.LinkedHashMap;
import java.util.Map;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class FitnessControllerTest {
    @Mock private FitnessService fitnessService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new FitnessController(fitnessService))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        UserContext.set(7L, "USER");
    }

    @AfterEach
    void tearDown() { UserContext.clear(); }

    @Test
    void returnsGoalMatchedPlanSuggestionContract() throws Exception {
        Map<String, Object> suggestion = new LinkedHashMap<String, Object>();
        suggestion.put("fitnessGoal", "减脂");
        suggestion.put("trainingDays", 4);
        suggestion.put("recoveryDays", 1);
        when(fitnessService.suggestPlan(7L)).thenReturn(suggestion);

        mockMvc.perform(get("/api/fitness/plan/suggestion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.fitnessGoal").value("减脂"))
                .andExpect(jsonPath("$.data.trainingDays").value(4));
    }

    @Test
    void rejectsInvalidPlanBeforeCallingService() throws Exception {
        mockMvc.perform(put("/api/fitness/plan").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"exerciseId\":1,\"durationMinutes\":-10,"
                                + "\"intensityLevel\":9,\"dayOfWeek\":\"星期八\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
        verifyNoInteractions(fitnessService);
    }
}
