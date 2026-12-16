package com.hrm.payroll.repository;

import com.hrm.payroll.entity.Payroll;
import com.hrm.payroll.enums.PayrollStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;

public interface PayrollRepository extends JpaRepository<Payroll, Long> {

    // ── Existence checks ──────────────────────────────────────────────────────

    /**
     * Guards against duplicate payroll generation.
     * Checked before inserting a new record for an employee+period.
     */
    boolean existsByEmployee_IdAndMonthAndYear(Long employeeId, int month, int year);

    // ── Single-record lookups ─────────────────────────────────────────────────

    /**
     * Fetches a specific payroll record for an employee and period.
     * Used to return existing records rather than generating duplicates.
     */
    Optional<Payroll> findByEmployee_IdAndMonthAndYear(Long employeeId, int month, int year);

    // ── Employee-scoped list ──────────────────────────────────────────────────

    /**
     * Returns all payslips for a given employee, newest period first.
     * Used by the employee self-service endpoint (/my) and HR per-employee view.
     */
    Page<Payroll> findByEmployee_IdOrderByYearDescMonthDesc(Long employeeId, Pageable pageable);

    /** The same list limited to some statuses: what an employee is allowed to see. */
    Page<Payroll> findByEmployee_IdAndStatusInOrderByYearDescMonthDesc(
            Long employeeId, Collection<PayrollStatus> statuses, Pageable pageable);

    // ── HR/Admin list — all employees ─────────────────────────────────────────

    /**
     * Returns all payroll records across employees, newest period first.
     * Supports optional filtering by month/year in a single JPQL query to
     * avoid separate endpoints for filtered vs. unfiltered lists.
     *
     * Passing null for month/year skips that filter (returns all periods).
     */
    @Query("""
            SELECT p FROM Payroll p
            WHERE (:month IS NULL OR p.month = :month)
              AND (:year  IS NULL OR p.year  = :year)
              AND (:status IS NULL OR p.status = :status)
            ORDER BY p.year DESC, p.month DESC
            """)
    Page<Payroll> findAllWithFilters(
            @Param("month")  Integer month,
            @Param("year")   Integer year,
            @Param("status") PayrollStatus status,
            Pageable pageable
    );

    /** Payslips with their employees for a range of periods (year * 12 + month). */
    @Query("""
            SELECT p FROM Payroll p JOIN FETCH p.employee
            WHERE p.year * 12 + p.month BETWEEN :from AND :to
            """)
    java.util.List<Payroll> findWithEmployeeBetween(@Param("from") int from, @Param("to") int to);

    /** Year, month and total net pay. A period is year * 12 + month, so it compares across years. */
    @Query("""
            SELECT p.year, p.month, SUM(p.netSalary) FROM Payroll p
            WHERE p.year * 12 + p.month BETWEEN :from AND :to
            GROUP BY p.year, p.month
            """)
    java.util.List<Object[]> sumNetByMonth(@Param("from") int from, @Param("to") int to);
}
