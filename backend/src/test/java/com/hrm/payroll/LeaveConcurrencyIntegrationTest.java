package com.hrm.payroll;

import com.hrm.payroll.dto.LeaveRequest;
import com.hrm.payroll.entity.Employee;
import com.hrm.payroll.entity.Role;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.enums.LeaveType;
import com.hrm.payroll.repository.EmployeeRepository;
import com.hrm.payroll.repository.LeaveRepository;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.LeaveService;
import com.hrm.payroll.support.FullStackTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Two applications for the same employee at the same moment must not both pass the balance check.
 * This needs real PostgreSQL row locking, so it cannot be tested with mocks.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = FullStackTestBase.NO_ENV_FILE)
class LeaveConcurrencyIntegrationTest extends FullStackTestBase {

    @Autowired private LeaveService leaveService;
    @Autowired private LeaveRepository leaveRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private UserRepository userRepository;

    private static LeaveRequest annual(String start, String end) {
        return LeaveRequest.builder()
                .leaveType(LeaveType.ANNUAL)
                .startDate(LocalDate.parse(start))
                .endDate(LocalDate.parse(end))
                .reason("Concurrency test")
                .build();
    }

    @Test
    void simultaneousRequestsCannotOverspendTheYearlyBalance() throws Exception {
        Employee employee = employeeRepository.save(Employee.builder()
                .name("Race Test").email("race.test@example.test")
                .department("QA").designation("Tester").salary(new BigDecimal("1000")).build());
        userRepository.save(User.builder()
                .username("race.test").password("not-a-real-hash").email("race.test@example.test")
                .role(Role.EMPLOYEE).employee(employee).build());

        // Annual allowance is 18 working days. Each request below is 10 working days and the
        // two do not overlap, so exactly one of them may be accepted.
        List<Callable<Boolean>> applications = List.of(
                () -> tryApply(annual("2027-04-05", "2027-04-16")),
                () -> tryApply(annual("2027-05-03", "2027-05-14")));

        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(applications.size());
        try {
            List<Future<Boolean>> futures = new ArrayList<>();
            for (Callable<Boolean> application : applications) {
                futures.add(pool.submit(() -> {
                    go.await();
                    return application.call();
                }));
            }
            go.countDown();

            int accepted = 0;
            for (Future<Boolean> future : futures) {
                if (future.get()) {
                    accepted++;
                }
            }

            assertThat(accepted).as("accepted applications").isEqualTo(1);
            assertThat(leaveRepository.findByEmployee_Id(employee.getId(),
                    org.springframework.data.domain.Pageable.unpaged()).getTotalElements()).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    private boolean tryApply(LeaveRequest request) {
        try {
            leaveService.applyLeave("race.test", request);
            return true;
        } catch (RuntimeException rejected) {
            return false;
        }
    }
}
