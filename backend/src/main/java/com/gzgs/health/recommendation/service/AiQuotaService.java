package com.gzgs.health.recommendation.service;

import com.gzgs.health.recommendation.entity.AiUsage;
import com.gzgs.health.recommendation.mapper.AiUsageMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/** 每个 AI 请求只在真正调用模型后记一次额度；超限时模型层直接回退本地规则。 */
@Service
public class AiQuotaService {
    private static final Logger LOGGER = LoggerFactory.getLogger(AiQuotaService.class);
    private static final BigDecimal MILLION = BigDecimal.valueOf(1000000);

    private final AiUsageMapper usageMapper;
    private final int dailyRequests;
    private final BigDecimal monthlyCostLimit;
    private final int alertPercent;
    private final BigDecimal inputCostPerMillion;
    private final BigDecimal outputCostPerMillion;
    private final BigDecimal reservationYuan;
    private final ThreadLocal<Context> current = new ThreadLocal<Context>();

    public AiQuotaService(AiUsageMapper usageMapper,
                          @Value("${ai.quota.daily-requests:10}") int dailyRequests,
                          @Value("${ai.quota.monthly-cost-limit-yuan:100}") BigDecimal monthlyCostLimit,
                          @Value("${ai.quota.alert-percent:80}") int alertPercent,
                          @Value("${ai.quota.input-cost-per-million:2}") BigDecimal inputCostPerMillion,
                          @Value("${ai.quota.output-cost-per-million:8}") BigDecimal outputCostPerMillion,
                          @Value("${ai.quota.reservation-yuan:0.05}") BigDecimal reservationYuan) {
        this.usageMapper = usageMapper;
        this.dailyRequests = Math.max(0, dailyRequests);
        this.monthlyCostLimit = nonNegative(monthlyCostLimit);
        this.alertPercent = Math.max(1, Math.min(100, alertPercent));
        this.inputCostPerMillion = nonNegative(inputCostPerMillion);
        this.outputCostPerMillion = nonNegative(outputCostPerMillion);
        this.reservationYuan = nonNegative(reservationYuan);
    }

    public Lease begin(Long userId, String requestType) {
        Context existing = current.get();
        if (existing != null) return new Lease(existing, false);
        boolean allowed = true;
        String reason = "OK";
        LocalDate today = LocalDate.now();
        if (userId != null) {
            if (dailyRequests > 0 && usageMapper.countUserDay(userId, today) >= dailyRequests) {
                allowed = false;
                reason = "DAILY_LIMIT";
            } else if (monthlyCostLimit.signum() > 0) {
                String month = today.format(DateTimeFormatter.ofPattern("yyyy-MM"));
                usageMapper.ensureBudget(month);
                if (usageMapper.reserveBudget(month, reservationYuan, monthlyCostLimit) != 1) {
                    allowed = false;
                    reason = "MONTHLY_BUDGET";
                }
            }
        }
        Context context = new Context(userId, requestType, allowed, reason);
        if (allowed && userId != null && monthlyCostLimit.signum() > 0) {
            context.budgetMonth = today.format(DateTimeFormatter.ofPattern("yyyy-MM"));
            context.reservedCost = reservationYuan;
        }
        current.set(context);
        return new Lease(context, true);
    }

    public Context current() { return current.get(); }

    public void recordModelTokens(Context context, String model, int promptTokens, int completionTokens) {
        if (context == null || !context.allowed || context.userId == null) return;
        int prompt = Math.max(0, promptTokens);
        int completion = Math.max(0, completionTokens);
        BigDecimal cost = BigDecimal.valueOf(prompt).multiply(inputCostPerMillion)
                .add(BigDecimal.valueOf(completion).multiply(outputCostPerMillion))
                .divide(MILLION, 6, RoundingMode.HALF_UP);
        context.promptTokens += prompt;
        context.completionTokens += completion;
        context.estimatedCost = context.estimatedCost.add(cost);
        AiUsage usage = context.usage;
        if (usage == null) {
            usage = new AiUsage();
            usage.setUserId(context.userId);
            usage.setRequestId(context.requestId);
            usage.setRequestType(context.requestType);
            usage.setModel(model == null ? "default" : model);
            usage.setUsageDate(LocalDate.now());
            usage.setPromptTokens(context.promptTokens);
            usage.setCompletionTokens(context.completionTokens);
            usage.setEstimatedCost(context.estimatedCost);
            usageMapper.insert(usage);
            context.usage = usage;
        } else {
            usage.setPromptTokens(context.promptTokens);
            usage.setCompletionTokens(context.completionTokens);
            usage.setEstimatedCost(context.estimatedCost);
            usageMapper.updateById(usage);
        }
        checkAlert(context);
    }

    private void checkAlert(Context context) {
        if (context.alerted || monthlyCostLimit.signum() <= 0) return;
        LocalDate first = LocalDate.now().withDayOfMonth(1);
        BigDecimal monthly = nonNegative(usageMapper.sumCost(first, first.plusMonths(1)));
        BigDecimal threshold = monthlyCostLimit.multiply(BigDecimal.valueOf(alertPercent)).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);
        if (monthly.compareTo(threshold) >= 0) {
            context.alerted = true;
            LOGGER.warn("AI 月度费用估算已达到告警阈值：{} 元 / {} 元", monthly, monthlyCostLimit);
        }
    }

    private BigDecimal nonNegative(BigDecimal value) {
        return value == null || value.signum() < 0 ? BigDecimal.ZERO : value;
    }

    public static class Context {
        private final Long userId;
        private final String requestId = UUID.randomUUID().toString();
        private final String requestType;
        private final boolean allowed;
        private final String reason;
        private int promptTokens;
        private int completionTokens;
        private BigDecimal estimatedCost = BigDecimal.ZERO;
        private AiUsage usage;
        private boolean alerted;
        private String budgetMonth;
        private BigDecimal reservedCost = BigDecimal.ZERO;

        Context(Long userId, String requestType, boolean allowed, String reason) {
            this.userId = userId;
            this.requestType = requestType == null || requestType.isEmpty() ? "AI" : requestType;
            this.allowed = allowed;
            this.reason = reason;
        }

        public boolean isAllowed() { return allowed; }
        public String getReason() { return reason; }
    }

    public class Lease implements AutoCloseable {
        private final Context context;
        private final boolean owner;
        private boolean closed;

        Lease(Context context, boolean owner) {
            this.context = context;
            this.owner = owner;
        }

        public boolean isAllowed() { return context.allowed; }
        public String getReason() { return context.reason; }

        @Override
        public void close() {
            if (!owner || closed) return;
            closed = true;
            if (context.allowed && context.budgetMonth != null) {
                usageMapper.settleBudget(context.budgetMonth, context.reservedCost, context.estimatedCost);
            }
            if (current.get() == context) current.remove();
        }
    }
}
