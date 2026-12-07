package com.hrm.payroll.entity;

import com.hrm.payroll.enums.PayrollStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Represents a single month's payroll record for one employee.
 *
 * Design decisions:
 * - All salary components are stored as computed columns so that historical
 *   payslips remain accurate even if company policy rates change later.
 * - The unique constraint on (employee_id, month, year) prevents duplicate
 *   payroll generation for the same period.
 * - Status follows a one-way lifecycle: DRAFT → FINALIZED → PAID.
 *   Only DRAFT records may be deleted; FINALIZED/PAID records are immutable.
 */
@Entity
@Table(
        name = "payrolls",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_payroll_employee_month_year",
                        columnNames = {"employee_id", "month", "year"}
                )
        },
        indexes = {
                @Index(name = "idx_payroll_employee_id",   columnList = "employee_id"),
                @Index(name = "idx_payroll_month_year",    columnList = "month, year"),
                @Index(name = "idx_payroll_status",        columnList = "status")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Payroll {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // ── Employee reference ────────────────────────────────────────────────────

    /**
     * The employee this payroll belongs to.
     * Lazy-loaded because payroll lists should not trigger employee fetches.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    // ── Pay period ────────────────────────────────────────────────────────────

    /** Calendar month (1 = January … 12 = December). */
    @Column(nullable = false)
    private Integer month;

    /** Four-digit calendar year (e.g. 2025). */
    @Column(nullable = false)
    private Integer year;

    // ── Attendance summary for the period ────────────────────────────────────

    /** Total business days (Mon–Fri) in the pay month. */
    @Column(nullable = false)
    private Integer workingDays;

    /** Days marked PRESENT or HALF_DAY (0.5) in the attendance table. */
    @Column(nullable = false, precision = 5, scale = 1)
    private BigDecimal presentDays;

    /**
     * Days covered by approved UNPAID leave in this month.
     * Used to compute the salary deduction for unpaid absences.
     */
    @Column(nullable = false, precision = 5, scale = 1)
    private BigDecimal unpaidLeaveDays;

    /**
     * Working days marked ABSENT in attendance and not already covered by approved unpaid leave.
     * Each one costs a day's pay (see absentDeduction).
     */
    @Builder.Default
    @Column(nullable = false, precision = 5, scale = 1)
    private BigDecimal absentDays = BigDecimal.ZERO.setScale(1);

    // ── Earnings ──────────────────────────────────────────────────────────────

    /** Employee's base salary as stored on the Employee profile at generation time. */
    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal basicSalary;

    /** House Rent Allowance — 40 % of basic salary. */
    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal hra;

    /** Transport Allowance — 10 % of basic salary. */
    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal transportAllowance;

    /** Medical Allowance — 5 % of basic salary. */
    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal medicalAllowance;

    /** basicSalary + hra + transportAllowance + medicalAllowance. */
    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal grossSalary;

    // ── Deductions ────────────────────────────────────────────────────────────

    /** Provident Fund — 12 % of basic salary. */
    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal pfDeduction;

    /** Professional Tax — flat ₹200 per month. */
    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal professionalTax;

    /** Income Tax — 5 % of gross salary (simplified annual slab). */
    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal incomeTax;

    /**
     * Per-day salary × unpaidLeaveDays.
     * Per-day salary = basicSalary / workingDays.
     */
    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal unpaidLeaveDeduction;

    /** Per-day salary × absentDays. */
    @Builder.Default
    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal absentDeduction = BigDecimal.ZERO.setScale(2);

    /** pfDeduction + professionalTax + incomeTax + unpaidLeaveDeduction + absentDeduction. */
    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal totalDeductions;

    // ── Net pay ───────────────────────────────────────────────────────────────

    /** grossSalary − totalDeductions. */
    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal netSalary;

    // ── Lifecycle ─────────────────────────────────────────────────────────────

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private PayrollStatus status = PayrollStatus.DRAFT;

    // ── Audit ─────────────────────────────────────────────────────────────────

    /** The HR/Admin user who triggered payroll generation. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "generated_by")
    private User generatedBy;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime generatedAt;

    /** Optional note added at generation time or during status update. */
    @Column(length = 500)
    private String remarks;
}
