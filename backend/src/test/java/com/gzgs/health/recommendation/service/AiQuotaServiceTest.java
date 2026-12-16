package com.gzgs.health.recommendation.service;

import com.gzgs.health.recommendation.entity.AiUsage;
import com.gzgs.health.recommendation.mapper.AiUsageMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiQuotaServiceTest {
    @Test
    void shouldRecordCostAndAllowWithinDailyBudget() {
        AiUsageMapper mapper = mock(AiUsageMapper.class);
        when(mapper.countUserDay(any(Long.class), any(LocalDate.class))).thenReturn(0L);
        when(mapper.sumCost(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(BigDecimal.ZERO, new BigDecimal("0.01"));
        when(mapper.reserveBudget(any(String.class), any(BigDecimal.class), any(BigDecimal.class))).thenReturn(1);
        AiQuotaService service = new AiQuotaService(mapper, 10, new BigDecimal("100"), 80,
                new BigDecimal("2"), new BigDecimal("8"), new BigDecimal("0.05"));

        try (AiQuotaService.Lease lease = service.begin(7L, "CHAT")) {
            assertTrue(lease.isAllowed());
            service.recordModelTokens(service.current(), "deepseek-chat", 1000, 500);
        }

        ArgumentCaptor<AiUsage> captor = ArgumentCaptor.forClass(AiUsage.class);
        verify(mapper).insert(captor.capture());
        verify(mapper).settleBudget(any(String.class), any(BigDecimal.class), any(BigDecimal.class));
        assertEquals(7L, captor.getValue().getUserId());
        assertEquals(1500, captor.getValue().getPromptTokens() + captor.getValue().getCompletionTokens());
        assertEquals(new BigDecimal("0.006000"), captor.getValue().getEstimatedCost());
    }

    @Test
    void shouldBlockWhenDailyQuotaIsExhausted() {
        AiUsageMapper mapper = mock(AiUsageMapper.class);
        when(mapper.countUserDay(any(Long.class), any(LocalDate.class))).thenReturn(10L);
        AiQuotaService service = new AiQuotaService(mapper, 10, new BigDecimal("100"), 80,
                new BigDecimal("2"), new BigDecimal("8"), new BigDecimal("0.05"));

        try (AiQuotaService.Lease lease = service.begin(7L, "CHAT")) {
            assertFalse(lease.isAllowed());
            assertEquals("DAILY_LIMIT", lease.getReason());
        }
    }

    @Test
    void shouldBlockWhenAtomicMonthlyReservationFails() {
        AiUsageMapper mapper = mock(AiUsageMapper.class);
        when(mapper.countUserDay(any(Long.class), any(LocalDate.class))).thenReturn(0L);
        when(mapper.reserveBudget(any(String.class), any(BigDecimal.class), any(BigDecimal.class))).thenReturn(0);
        AiQuotaService service = new AiQuotaService(mapper, 10, new BigDecimal("100"), 80,
                new BigDecimal("2"), new BigDecimal("8"), new BigDecimal("0.05"));

        try (AiQuotaService.Lease lease = service.begin(7L, "CHAT")) {
            assertFalse(lease.isAllowed());
            assertEquals("MONTHLY_BUDGET", lease.getReason());
        }
    }
}
