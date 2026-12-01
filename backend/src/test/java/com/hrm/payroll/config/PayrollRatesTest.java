package com.hrm.payroll.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class PayrollRatesTest {

    @Configuration
    @EnableConfigurationProperties(PayrollRates.class)
    static class TestConfig {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(org.springframework.boot.autoconfigure.AutoConfigurations
                    .of(ConfigurationPropertiesAutoConfiguration.class))
            .withUserConfiguration(TestConfig.class);

    @Test
    void withNoConfigurationTheDefaultsEqualTheOriginalHardcodedRates() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            PayrollRates rates = context.getBean(PayrollRates.class);
            assertThat(rates.houseRentAllowance()).isEqualByComparingTo("0.40");
            assertThat(rates.transportAllowance()).isEqualByComparingTo("0.10");
            assertThat(rates.medicalAllowance()).isEqualByComparingTo("0.05");
            assertThat(rates.providentFund()).isEqualByComparingTo("0.12");
            assertThat(rates.incomeTax()).isEqualByComparingTo("0.05");
            assertThat(rates.professionalTaxFlat()).isEqualByComparingTo("200.00");
        });
    }

    @Test
    void valuesCanBeOverriddenThroughConfiguration() {
        runner.withPropertyValues(
                        "payroll.rates.provident-fund=0.10",
                        "payroll.rates.professional-tax-flat=150.50")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    PayrollRates rates = context.getBean(PayrollRates.class);
                    assertThat(rates.providentFund()).isEqualByComparingTo("0.10");
                    assertThat(rates.professionalTaxFlat()).isEqualByComparingTo("150.50");
                    // Untouched values keep their defaults.
                    assertThat(rates.houseRentAllowance()).isEqualByComparingTo("0.40");
                });
    }

    @Test
    void aRateAboveOneHundredPercentStopsStartup() {
        runner.withPropertyValues("payroll.rates.income-tax=1.5")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void aNegativeRateStopsStartup() {
        runner.withPropertyValues("payroll.rates.house-rent-allowance=-0.1")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void aNegativeFlatTaxStopsStartup() {
        runner.withPropertyValues("payroll.rates.professional-tax-flat=-1")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void aNonNumericRateStopsStartup() {
        runner.withPropertyValues("payroll.rates.provident-fund=twelve")
                .run(context -> assertThat(context).hasFailed());
    }
}
