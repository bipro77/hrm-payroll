package com.hrm.payroll.config;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;

/**
 * Salary component rates, bound from {@code payroll.rates.*}.
 *
 * Rates are fractions (0.40 = 40 %). Override per environment in application.properties or
 * with environment variables such as {@code PAYROLL_RATES_PROVIDENT_FUND=0.10}.
 *
 * The application refuses to start if a value is missing, negative, or above 100 %, so a
 * typo can never silently produce wrong salaries. A changed rate applies only to payroll
 * generated afterwards; stored payroll records are never recalculated.
 *
 * The defaults are the rates that were previously hardcoded, so behaviour is unchanged
 * until a value is overridden.
 */
@Validated
@ConfigurationProperties(prefix = "payroll.rates")
public record PayrollRates(

        /** House Rent Allowance, as a fraction of basic salary. */
        @DefaultValue("0.40")
        @NotNull @DecimalMin("0.0") @DecimalMax("1.0") @Digits(integer = 1, fraction = 4)
        BigDecimal houseRentAllowance,

        /** Transport Allowance, as a fraction of basic salary. */
        @DefaultValue("0.10")
        @NotNull @DecimalMin("0.0") @DecimalMax("1.0") @Digits(integer = 1, fraction = 4)
        BigDecimal transportAllowance,

        /** Medical Allowance, as a fraction of basic salary. */
        @DefaultValue("0.05")
        @NotNull @DecimalMin("0.0") @DecimalMax("1.0") @Digits(integer = 1, fraction = 4)
        BigDecimal medicalAllowance,

        /** Provident Fund (employee contribution), as a fraction of basic salary. */
        @DefaultValue("0.12")
        @NotNull @DecimalMin("0.0") @DecimalMax("1.0") @Digits(integer = 1, fraction = 4)
        BigDecimal providentFund,

        /** Income tax, as a fraction of gross salary (simplified flat rate). */
        @DefaultValue("0.05")
        @NotNull @DecimalMin("0.0") @DecimalMax("1.0") @Digits(integer = 1, fraction = 4)
        BigDecimal incomeTax,

        /** Professional tax: a flat amount deducted each month. */
        @DefaultValue("200.00")
        @NotNull @DecimalMin("0.0") @Digits(integer = 9, fraction = 2)
        BigDecimal professionalTaxFlat
) {
}
