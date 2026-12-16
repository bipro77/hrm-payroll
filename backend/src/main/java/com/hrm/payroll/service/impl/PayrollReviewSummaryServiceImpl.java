package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.PayrollReviewResponse;
import com.hrm.payroll.dto.PayrollReviewSummaryResponse;
import com.hrm.payroll.dto.PayrollWarning;
import com.hrm.payroll.exception.AiUnavailableException;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.service.AiTextGenerator;
import com.hrm.payroll.service.AiUsageLimiter;
import com.hrm.payroll.service.PayrollReviewService;
import com.hrm.payroll.service.PayrollReviewSummaryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Month;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PayrollReviewSummaryServiceImpl implements PayrollReviewSummaryService {

    /** Enough for a summary; the list on screen always shows every flagged draft. */
    private static final int MAX_EMPLOYEES = 20;
    private static final Pattern LABEL = Pattern.compile("Employee [A-Z]\\b");
    private static final Pattern NUMBER = Pattern.compile("\\d+(?:\\.\\d+)?");

    private static final String INSTRUCTION = """
            You help an HR officer before they approve a month's draft payslips. From the facts given,
            write at most three short sentences in plain English saying what to check first.
            Refer to people only by the labels in the facts, such as "Employee A".
            Do not add facts, numbers, causes or advice that the facts do not support. No lists, no markdown.""";

    private final PayrollReviewService reviewService;
    private final AiTextGenerator generator;
    private final AiUsageLimiter usageLimiter;

    @Override
    public PayrollReviewSummaryResponse summarize(String username, int month, int year) {
        PayrollReviewResponse review = reviewService.review(month, year);
        if (review.flagged().isEmpty()) {
            throw new BadRequestException("There is nothing to summarise for this month");
        }
        if (!generator.isAvailable()) {
            throw new AiUnavailableException("AI is switched off. The list shows everything to check.");
        }
        if (!usageLimiter.tryAcquire(username)) {
            throw new AiUnavailableException("The AI limit is used up for now. The list shows everything to check.");
        }

        Map<String, String> names = new HashMap<>();
        String facts = facts(review, names);
        String answer = generator.generate(INSTRUCTION, facts)
                .filter(text -> saysNothingNew(text, facts, names.keySet()))
                .orElseThrow(() -> new AiUnavailableException(
                        "The AI gave no usable summary. Please try again, or use the list."));

        // The names are put back here, on our side.
        return new PayrollReviewSummaryResponse(
                LABEL.matcher(answer).replaceAll(label -> Matcher.quoteReplacement(names.get(label.group()))));
    }

    private static String facts(PayrollReviewResponse review, Map<String, String> names) {
        List<String> lines = new ArrayList<>();
        lines.add("Pay period: %s %d. Drafts checked: %d. Drafts flagged: %d.".formatted(
                Month.of(review.month()).getDisplayName(TextStyle.FULL, Locale.ENGLISH), review.year(),
                review.draftsChecked(), review.flagged().size()));
        int shown = Math.min(review.flagged().size(), MAX_EMPLOYEES);
        for (int i = 0; i < shown; i++) {
            PayrollReviewResponse.Item item = review.flagged().get(i);
            String label = "Employee " + (char) ('A' + i);
            names.put(label, item.employeeName());
            lines.add(label + ": " + item.warnings().stream()
                    .map(PayrollWarning::anonymousFact)
                    .collect(Collectors.joining("; ")) + ".");
        }
        return String.join("\n", lines);
    }

    /** The model's answer is untrusted: a label or a number that is not in the facts rejects it. */
    private static boolean saysNothingNew(String answer, String facts, Set<String> labels) {
        Set<String> numbers = NUMBER.matcher(facts).results().map(MatchResult::group).collect(Collectors.toSet());
        return LABEL.matcher(answer).results().allMatch(label -> labels.contains(label.group()))
                && NUMBER.matcher(answer).results().allMatch(number -> numbers.contains(number.group()));
    }
}
