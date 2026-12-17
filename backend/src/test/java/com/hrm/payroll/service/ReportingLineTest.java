package com.hrm.payroll.service;

import com.hrm.payroll.entity.Employee;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.repository.EmployeeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class ReportingLineTest {

    @Mock private EmployeeRepository employees;

    private ReportingLine reportingLine;
    // top <- middle <- bottom: top has no manager, bottom reports to middle, middle to top.
    private Employee top;
    private Employee middle;
    private Employee bottom;

    @BeforeEach
    void setUp() {
        reportingLine = new ReportingLine(employees);
        top = Employee.builder().id(1L).name("Top").build();
        middle = Employee.builder().id(2L).name("Middle").manager(top).build();
        bottom = Employee.builder().id(3L).name("Bottom").manager(middle).build();
        for (Employee e : new Employee[] {top, middle, bottom}) {
            lenient().when(employees.findById(e.getId())).thenReturn(Optional.of(e));
        }
    }

    @Test
    void anyoneNotBelowThemCanBeChosenAsManager() {
        assertThat(reportingLine.resolveManager(3L, 1L)).isSameAs(top);
        assertThat(reportingLine.resolveManager(null, 3L)).isSameAs(bottom);
    }

    @Test
    void aNewEmployeeHasNoChainToCheckSoAnyExistingManagerWorks() {
        assertThat(reportingLine.resolveManager(null, 2L)).isSameAs(middle);
    }

    @Test
    void nobodyCanReportToThemselves() {
        assertThatThrownBy(() -> reportingLine.resolveManager(2L, 2L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("themselves");
    }

    @Test
    void aDirectLoopIsRefused() {
        // Top would report to Middle, who already reports to Top.
        assertThatThrownBy(() -> reportingLine.resolveManager(1L, 2L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("chain of managers");
    }

    @Test
    void aLongerLoopIsRefused() {
        // Top would report to Bottom: Bottom -> Middle -> Top -> Bottom.
        assertThatThrownBy(() -> reportingLine.resolveManager(1L, 3L))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void aManagerWhoDoesNotExistIsRefused() {
        assertThatThrownBy(() -> reportingLine.resolveManager(1L, 99L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("does not exist");
    }

    @Test
    void existingBadDataWithALoopDoesNotHangTheCheck() {
        Employee a = Employee.builder().id(10L).name("A").build();
        Employee b = Employee.builder().id(11L).name("B").manager(a).build();
        a.setManager(b);
        lenient().when(employees.findById(10L)).thenReturn(Optional.of(a));

        assertThat(reportingLine.resolveManager(50L, 10L)).isSameAs(a);
    }
}
