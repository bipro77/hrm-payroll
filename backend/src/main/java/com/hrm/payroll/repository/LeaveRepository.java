package com.hrm.payroll.repository;

import com.hrm.payroll.entity.Leave;
import com.hrm.payroll.enums.LeaveStatus;
import com.hrm.payroll.enums.LeaveType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface LeaveRepository extends JpaRepository<Leave, Long> {

    Page<Leave> findByEmployee_Id(Long employeeId, Pageable pageable);

    Page<Leave> findByStatus(LeaveStatus status, Pageable pageable);

    // Detects date-range collisions against active (PENDING/APPROVED) leaves for the same employee.
    // Prevents double-booking by checking whether any existing leave overlaps [startDate, endDate].
    @Query("""
            SELECT COUNT(l) > 0 FROM Leave l
            WHERE l.employee.id = :employeeId
              AND l.status IN (com.hrm.payroll.enums.LeaveStatus.PENDING,
                               com.hrm.payroll.enums.LeaveStatus.APPROVED)
              AND l.startDate <= :endDate
              AND l.endDate   >= :startDate
            """)
    boolean existsOverlappingLeave(
            @Param("employeeId") Long employeeId,
            @Param("startDate")  LocalDate startDate,
            @Param("endDate")    LocalDate endDate
    );

    /**
     * Active (PENDING or APPROVED) leaves of one type that overlap a date range.
     *
     * Used to work out how much of a yearly allowance is already taken. Callers
     * count only the days that fall inside the range, so leaves that cross a
     * year boundary are split correctly.
     */
    @Query("""
            SELECT l FROM Leave l
            WHERE l.employee.id = :employeeId
              AND l.leaveType   = :leaveType
              AND l.status IN (com.hrm.payroll.enums.LeaveStatus.PENDING,
                               com.hrm.payroll.enums.LeaveStatus.APPROVED)
              AND l.startDate <= :lastDay
              AND l.endDate   >= :firstDay
            """)
    List<Leave> findActiveLeavesOfTypeOverlapping(
            @Param("employeeId") Long employeeId,
            @Param("leaveType")  LeaveType leaveType,
            @Param("firstDay")   LocalDate firstDay,
            @Param("lastDay")    LocalDate lastDay
    );

    /** Ids of employees with approved leave (of any type) covering the given day. */
    @Query("""
            SELECT DISTINCT l.employee.id FROM Leave l
            WHERE l.status = com.hrm.payroll.enums.LeaveStatus.APPROVED
              AND l.startDate <= :date
              AND l.endDate   >= :date
            """)
    List<Long> findEmployeeIdsOnApprovedLeave(@Param("date") LocalDate date);

    /**
     * Fetches approved UNPAID leave records that overlap with the given date range.
     *
     * Used by payroll calculation to determine how many unpaid absence days fall
     * within a pay month. The overlap condition (startDate <= lastDay AND endDate >= firstDay)
     * catches leaves that span month boundaries correctly.
     * The Java service calculates the exact overlap days to handle partial-month leaves.
     */
    @Query("""
            SELECT l FROM Leave l
            WHERE l.employee.id = :employeeId
              AND l.status   = com.hrm.payroll.enums.LeaveStatus.APPROVED
              AND l.leaveType = com.hrm.payroll.enums.LeaveType.UNPAID
              AND l.startDate <= :lastDay
              AND l.endDate   >= :firstDay
            """)
    List<Leave> findApprovedUnpaidLeavesOverlappingMonth(
            @Param("employeeId") Long employeeId,
            @Param("firstDay")   LocalDate firstDay,
            @Param("lastDay")    LocalDate lastDay
    );
}
