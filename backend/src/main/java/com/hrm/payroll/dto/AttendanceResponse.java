package com.hrm.payroll.dto;

import com.hrm.payroll.enums.AttendanceStatus;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AttendanceResponse {

    private Long id;
    private Long employeeId;
    private String employeeName;
    private LocalDate attendanceDate;
    private LocalTime checkInTime;
    private LocalTime checkOutTime;
    private Double hoursWorked;
    private AttendanceStatus status;
    private String notes;
    private Long recordedById;
    private String recordedByUsername;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
