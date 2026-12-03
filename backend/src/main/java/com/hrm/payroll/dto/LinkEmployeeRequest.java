package com.hrm.payroll.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class LinkEmployeeRequest {

    @NotNull(message = "employeeId is required")
    private Long employeeId;
}
