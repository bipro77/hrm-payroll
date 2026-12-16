package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.PayrollReviewResponse;
import com.hrm.payroll.dto.PayrollWarning;
import com.hrm.payroll.entity.Payroll;
import com.hrm.payroll.enums.AuditAction;
import com.hrm.payroll.enums.PayrollStatus;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.repository.PayrollRepository;
import com.hrm.payroll.service.AiTextGenerator;
import com.hrm.payroll.service.AuditService;
import com.hrm.payroll.service.PayrollReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PayrollReviewServiceImpl implements PayrollReviewService {

    /** A change in net pay of at least this many percent is worth a look. */
    private static final BigDecimal NET_CHANGE_PERCENT = BigDecimal.valueOf(20);
    /** More unpaid days than this (absent plus unpaid leave) is worth a look. */
    private static final BigDecimal UNPAID_DAYS = BigDecimal.valueOf(3);

    private final PayrollRepository payrollRepository;
    private final AuditService auditService;
    private final AiTextGenerator generator;

    @Override
    @Transactional(readOnly = true)
    public PayrollReviewResponse review(int month, int year) {
        if (month < 1 || month > 12 || year < 2000 || year > 2100) {
            throw new BadRequestException("Choose a month from 1 to 12 and a year from 2000 to 2100");
        }
        YearMonth period = YearMonth.of(year, month);

        // Both months in one query, so that the check does not cost a query per employee.
        List<Payroll> payrolls = payrollRepository.findWithEmployeeBetween(index(period.minusMonths(1)), index(period));
        Map<Long, Payroll> previous = payrolls.stream()
                .filter(p -> !isIn(p, period))
                .collect(Collectors.toMap(p -> p.getEmployee().getId(), Function.identity()));
        List<Payroll> drafts = payrolls.stream()
                .filter(p -> isIn(p, period) && p.getStatus() == PayrollStatus.DRAFT)
                .sorted(Comparator.comparing((Payroll p) -> p.getEmployee().getName()))
                .toList();

        List<PayrollReviewResponse.Item> flagged = drafts.stream()
                .map(p -> new PayrollReviewResponse.Item(p.getId(), p.getEmployee().getName(), p.getNetSalary(),
                        warnings(p, previous.get(p.getEmployee().getId()))))
                .filter(item -> !item.warnings().isEmpty())
                .toList();

        auditService.recordRead(AuditAction.PAYROLL_LIST_VIEWED, "PAYROLL", null,
                "draft review month=" + month + " year=" + year);

        return new PayrollReviewResponse(month, year, drafts.size(), flagged, generator.isAvailable());
    }

    private static List<PayrollWarning> warnings(Payroll current, Payroll before) {
        List<PayrollWarning> warnings = new ArrayList<>();

        if (current.getNetSalary().signum() == 0) {
            warnings.add(new PayrollWarning("ZERO_NET_PAY", "Net pay is zero.", "net pay is zero"));
        }
        if (before != null) {
            compare(current, before, warnings);
        }

        BigDecimal unpaidDays = current.getAbsentDays().add(current.getUnpaidLeaveDays());
        if (unpaidDays.compareTo(UNPAID_DAYS) > 0) {
            warnings.add(new PayrollWarning("MANY_UNPAID_DAYS",
                    days(unpaidDays) + " unpaid days (absent or unpaid leave) are deducted.",
                    days(unpaidDays) + " unpaid days are deducted"));
        }
        if (current.getPresentDays().signum() == 0 && unpaidDays.signum() == 0) {
            warnings.add(new PayrollWarning("NO_ATTENDANCE",
                    "No attendance is recorded, yet nothing is deducted.",
                    "no attendance is recorded, yet nothing is deducted"));
        }
        return warnings;
    }

    private static void compare(Payroll current, Payroll before, List<PayrollWarning> warnings) {
        BigDecimal previousNet = before.getNetSalary();
        BigDecimal difference = current.getNetSalary().subtract(previousNet);
        // A percentage of nothing is meaningless, so a zero month is not compared.
        if (previousNet.signum() > 0) {
            BigDecimal percent = difference.abs().multiply(BigDecimal.valueOf(100))
                    .divide(previousNet, 1, RoundingMode.HALF_UP);
            if (percent.compareTo(NET_CHANGE_PERCENT) >= 0) {
                warnings.add(new PayrollWarning("NET_PAY_CHANGED", "Net pay is %s%% %s than last month (%s, was %s)."
                        .formatted(percent.stripTrailingZeros().toPlainString(),
                                difference.signum() > 0 ? "higher" : "lower",
                                money(current.getNetSalary()), money(previousNet)),
                        "net pay is %s%% %s than last month"
                                .formatted(percent.stripTrailingZeros().toPlainString(),
                                        difference.signum() > 0 ? "higher" : "lower")));
            }
        }
        if (current.getBasicSalary().compareTo(before.getBasicSalary()) != 0) {
            warnings.add(new PayrollWarning("BASIC_SALARY_CHANGED", "Basic salary changed from %s to %s."
                    .formatted(money(before.getBasicSalary()), money(current.getBasicSalary())),
                    "basic salary changed"));
        }
    }

    private static int index(YearMonth month) {
        return month.getYear() * 12 + month.getMonthValue();
    }

    private static boolean isIn(Payroll payroll, YearMonth month) {
        return payroll.getMonth() == month.getMonthValue() && payroll.getYear() == month.getYear();
    }

    private static String days(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private static String money(BigDecimal amount) {
        return NumberFormat.getCurrencyInstance(Locale.US).format(amount);
    }
}
