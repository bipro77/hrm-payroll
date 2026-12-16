package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.PayrollResponse;
import com.hrm.payroll.entity.Payroll;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Month;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Words a payslip from figures the payroll already holds. All arithmetic happens here, so a model
 * only ever rephrases. The text carries amounts and day counts, never a name, ID or remark.
 */
final class PayslipSummaryWriter {

    private static final Pattern AMOUNT = Pattern.compile("\\$\\s?(\\d[\\d,]*(?:\\.\\d+)?)");

    private PayslipSummaryWriter() {
    }

    /** @param previous the released payslip of the month before, or null */
    static String write(PayrollResponse current, Payroll previous) {
        YearMonth period = YearMonth.of(current.getYear(), current.getMonth());
        List<String> lines = new ArrayList<>();
        lines.add("Your net pay for %s is %s: a gross salary of %s minus deductions of %s.".formatted(
                label(period), money(current.getNetSalary()),
                money(current.getGrossSalary()), money(current.getTotalDeductions())));

        List<String> deductions = new ArrayList<>();
        add(deductions, "provident fund", current.getPfDeduction(), null);
        add(deductions, "professional tax", current.getProfessionalTax(), null);
        add(deductions, "income tax", current.getIncomeTax(), null);
        add(deductions, "unpaid leave", current.getUnpaidLeaveDeduction(), current.getUnpaidLeaveDays());
        add(deductions, "absence", current.getAbsentDeduction(), current.getAbsentDays());
        if (!deductions.isEmpty()) {
            lines.add("Deductions: " + String.join(", ", deductions) + ".");
        }

        lines.add(comparison(current, previous, period.minusMonths(1)));
        return String.join("\n", lines);
    }

    /** True when every dollar amount in the text is one that the summary states. */
    static boolean usesOnlyAmountsFrom(String text, String summary) {
        List<BigDecimal> known = amounts(summary);
        return amounts(text).stream()
                .allMatch(amount -> known.stream().anyMatch(other -> other.compareTo(amount) == 0));
    }

    private static List<BigDecimal> amounts(String text) {
        Matcher matcher = AMOUNT.matcher(text);
        List<BigDecimal> found = new ArrayList<>();
        while (matcher.find()) {
            found.add(new BigDecimal(matcher.group(1).replace(",", "")));
        }
        return found;
    }

    private static String comparison(PayrollResponse current, Payroll previous, YearMonth before) {
        if (previous == null) {
            return "There is no released payslip for " + label(before) + " to compare with.";
        }
        BigDecimal net = current.getNetSalary().subtract(previous.getNetSalary());
        List<String> changes = new ArrayList<>();
        change(changes, "gross salary", current.getGrossSalary(), previous.getGrossSalary());
        change(changes, "provident fund", current.getPfDeduction(), previous.getPfDeduction());
        change(changes, "professional tax", current.getProfessionalTax(), previous.getProfessionalTax());
        change(changes, "income tax", current.getIncomeTax(), previous.getIncomeTax());
        change(changes, "unpaid leave deduction",
                current.getUnpaidLeaveDeduction(), previous.getUnpaidLeaveDeduction());
        change(changes, "absence deduction", current.getAbsentDeduction(), previous.getAbsentDeduction());

        String headline = net.signum() == 0
                ? "Net pay is the same as in " + label(before)
                : "Net pay is %s %s than in %s".formatted(
                        money(net.abs()), net.signum() > 0 ? "higher" : "lower", label(before));
        return changes.isEmpty()
                ? headline + "."
                : headline + ". What changed: " + changes.stream().collect(Collectors.joining(", ")) + ".";
    }

    private static void add(List<String> items, String name, BigDecimal amount, BigDecimal days) {
        if (amount == null || amount.signum() == 0) {
            return;
        }
        String item = name + " " + money(amount);
        if (days != null && days.signum() > 0) {
            String count = days.stripTrailingZeros().toPlainString();
            item += " (" + count + ("1".equals(count) ? " day)" : " days)");
        }
        items.add(item);
    }

    private static void change(List<String> changes, String name, BigDecimal now, BigDecimal then) {
        BigDecimal difference = now.subtract(then);
        if (difference.signum() != 0) {
            changes.add("%s %s by %s".formatted(
                    name, difference.signum() > 0 ? "up" : "down", money(difference.abs())));
        }
    }

    private static String money(BigDecimal amount) {
        return NumberFormat.getCurrencyInstance(Locale.US).format(amount);
    }

    private static String label(YearMonth period) {
        return Month.of(period.getMonthValue()).getDisplayName(TextStyle.FULL, Locale.US) + " " + period.getYear();
    }
}
