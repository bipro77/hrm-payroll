package com.hrm.payroll.dto;

import com.hrm.payroll.enums.PayrollStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;

/**
 * Request body for advancing a payroll record's lifecycle status.
 *
 * Allowed transitions (enforced in the service layer):
 *   DRAFT → FINALIZED
 *   FINALIZED → PAID
 *
 * Remarks are optional but encouraged when finalizing, so the audit trail
 * records who verified the numbers and when.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PayrollStatusUpdateRequest {

    @NotNull(message = "Status is required")
    private PayrollStatus status;

    @Size(max = 500, message = "Remarks cannot exceed 500 characters")
    private String remarks;
}
