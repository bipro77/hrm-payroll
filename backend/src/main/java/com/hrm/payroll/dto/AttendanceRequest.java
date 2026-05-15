package com.hrm.payroll.dto;

import com.hrm.payroll.enums.AttendanceStatus;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AttendanceRequest {

    // Used only by HR for override — employees use check-in/check-out endpoints
    private LocalDate attendanceDate;

    private LocalTime checkInTime;

    private LocalTime checkOutTime;

    // HR override only
    private AttendanceStatus status;

    @Size(max = 300, message = "Notes cannot exceed 300 characters")
    private String notes;
}
