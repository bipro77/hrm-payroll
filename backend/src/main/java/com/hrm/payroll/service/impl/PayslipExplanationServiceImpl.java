package com.hrm.payroll.service.impl;

import com.hrm.payroll.config.AiProperties;
import com.hrm.payroll.dto.PayrollResponse;
import com.hrm.payroll.dto.PayslipExplanationResponse;
import com.hrm.payroll.dto.PayslipExplanationResponse.Source;
import com.hrm.payroll.entity.Payroll;
import com.hrm.payroll.enums.PayrollStatus;
import com.hrm.payroll.exception.PayslipNotReleasedException;
import com.hrm.payroll.repository.PayrollRepository;
import com.hrm.payroll.service.AiTextGenerator;
import com.hrm.payroll.service.PayrollService;
import com.hrm.payroll.service.PayslipExplanationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Deliberately not transactional: the model can take seconds to answer and must not hold a
 * database connection while it does.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PayslipExplanationServiceImpl implements PayslipExplanationService {

    static final String INSTRUCTION = """
            You explain a payslip to the employee who received it. Rewrite the facts you are given
            in 3 to 5 short sentences of plain, friendly English. Use only those facts. Copy every
            amount exactly and do not calculate, add or round any number. Do not give advice and do
            not guess at reasons that are not stated. Reply with plain text only.""";

    private static final Duration CACHE_TTL = Duration.ofDays(30);
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("yyyyMMddHH");

    private final PayrollService payrollService;
    private final PayrollRepository payrollRepository;
    private final AiTextGenerator generator;
    private final AiProperties properties;
    private final StringRedisTemplate redisTemplate;

    @Override
    public PayslipExplanationResponse explain(Long payrollId, String username) {
        // Ownership, the draft rule for employees and the audit record are those of the payslip itself.
        PayrollResponse payslip = payrollService.getPayrollById(payrollId, username);
        if (payslip.getStatus() == PayrollStatus.DRAFT) {
            throw new PayslipNotReleasedException("A payslip can be explained once it is finalised");
        }

        String summary = PayslipSummaryWriter.write(payslip, previousReleased(payslip));
        if (!generator.isAvailable()) {
            return new PayslipExplanationResponse(summary, Source.SUMMARY);
        }

        // The key covers the figures, so a changed or re-used payslip ID cannot serve an old answer.
        String cacheKey = "ai:payslip:" + payrollId + ":" + hash(generator.modelId() + "\n" + summary);
        String cached = redisTemplate.opsForValue().get(cacheKey);
        if (cached != null) {
            return new PayslipExplanationResponse(cached, Source.AI);
        }

        Optional<String> answer = withinLimits(username)
                ? generator.generate(INSTRUCTION, summary)
                : Optional.empty();
        if (answer.isPresent() && !PayslipSummaryWriter.usesOnlyAmountsFrom(answer.get(), summary)) {
            log.warn("Discarded an explanation of payroll {} that stated an unknown amount", payrollId);
            answer = Optional.empty();
        }
        if (answer.isEmpty()) {
            return new PayslipExplanationResponse(summary, Source.SUMMARY);
        }
        redisTemplate.opsForValue().set(cacheKey, answer.get(), CACHE_TTL);
        return new PayslipExplanationResponse(answer.get(), Source.AI);
    }

    private Payroll previousReleased(PayrollResponse payslip) {
        YearMonth before = YearMonth.of(payslip.getYear(), payslip.getMonth()).minusMonths(1);
        return payrollRepository
                .findByEmployee_IdAndMonthAndYear(payslip.getEmployeeId(), before.getMonthValue(), before.getYear())
                .filter(payroll -> payroll.getStatus() != PayrollStatus.DRAFT)
                .orElse(null);
    }

    /** Counts a call to the model against the caller's hour and, if that passes, against the day. */
    private boolean withinLimits(String username) {
        LocalDateTime now = LocalDateTime.now(Clock.systemUTC());
        return count("ai:limit:user:" + username + ":" + HOUR.format(now), Duration.ofHours(1))
                        <= properties.userHourlyLimit()
                && count("ai:limit:day:" + now.toLocalDate(), Duration.ofDays(1)) <= properties.dailyLimit();
    }

    private long count(String key, Duration ttl) {
        Long value = redisTemplate.opsForValue().increment(key);
        if (value != null && value == 1) {
            redisTemplate.expire(key, ttl);
        }
        return value == null ? Long.MAX_VALUE : value;
    }

    private static String hash(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
