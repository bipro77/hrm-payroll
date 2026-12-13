package com.hrm.payroll.repository;

import com.hrm.payroll.entity.Attendance;
import com.hrm.payroll.enums.AttendanceStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AttendanceRepository extends JpaRepository<Attendance, Long> {

    Optional<Attendance> findByEmployee_IdAndAttendanceDate(Long employeeId, LocalDate date);

    boolean existsByEmployee_IdAndAttendanceDate(Long employeeId, LocalDate date);

    Page<Attendance> findByEmployee_Id(Long employeeId, Pageable pageable);

    Page<Attendance> findAll(Pageable pageable);

    // Fetches all attendance records for an employee within a date range — used for monthly summary
    @Query("""
            SELECT a FROM Attendance a
            WHERE a.employee.id = :employeeId
              AND a.attendanceDate >= :from
              AND a.attendanceDate <= :to
            ORDER BY a.attendanceDate ASC
            """)
    List<Attendance> findByEmployeeIdAndDateRange(
            @Param("employeeId") Long employeeId,
            @Param("from")       LocalDate from,
            @Param("to")         LocalDate to
    );

    // Counts records grouped by status for a given employee and month — drives summary DTO
    @Query("""
            SELECT a.status, COUNT(a) FROM Attendance a
            WHERE a.employee.id = :employeeId
              AND YEAR(a.attendanceDate)  = :year
              AND MONTH(a.attendanceDate) = :month
            GROUP BY a.status
            """)
    List<Object[]> countByStatusForMonth(
            @Param("employeeId") Long employeeId,
            @Param("year")       int year,
            @Param("month")      int month
    );

    // Dates marked ABSENT in a range — payroll deducts the working days among them
    @Query("""
            SELECT a.attendanceDate FROM Attendance a
            WHERE a.employee.id = :employeeId
              AND a.status = com.hrm.payroll.enums.AttendanceStatus.ABSENT
              AND a.attendanceDate >= :from
              AND a.attendanceDate <= :to
            ORDER BY a.attendanceDate ASC
            """)
    List<LocalDate> findAbsentDates(
            @Param("employeeId") Long employeeId,
            @Param("from")       LocalDate from,
            @Param("to")         LocalDate to
    );

    // Sums hours worked for an employee in a given month
    @Query("""
            SELECT COALESCE(SUM(a.hoursWorked), 0.0) FROM Attendance a
            WHERE a.employee.id = :employeeId
              AND YEAR(a.attendanceDate)  = :year
              AND MONTH(a.attendanceDate) = :month
              AND a.hoursWorked IS NOT NULL
            """)
    double sumHoursWorkedForMonth(
            @Param("employeeId") Long employeeId,
            @Param("year")       int year,
            @Param("month")      int month
    );

    // Filters all attendance by date range — HR overview use case
    @Query("""
            SELECT a FROM Attendance a
            WHERE a.attendanceDate >= :from
              AND a.attendanceDate <= :to
            """)
    Page<Attendance> findAllByDateRange(
            @Param("from") LocalDate from,
            @Param("to")   LocalDate to,
            Pageable pageable
    );

    // Filters a specific employee's attendance by date range and optional status
    @Query("""
            SELECT a FROM Attendance a
            WHERE a.employee.id = :employeeId
              AND (CAST(:from AS date) IS NULL OR a.attendanceDate >= :from)
              AND (CAST(:to   AS date) IS NULL OR a.attendanceDate <= :to)
              AND (CAST(:status AS string) IS NULL OR a.status = :status)
            """)
    Page<Attendance> findByEmployeeIdWithFilters(
            @Param("employeeId") Long employeeId,
            @Param("from")       LocalDate from,
            @Param("to")         LocalDate to,
            @Param("status")     AttendanceStatus status,
            Pageable pageable
    );

    // Counts employees marked present (full or half day) on a given date — drives the dashboard stat
    @Query("""
            SELECT COUNT(a) FROM Attendance a
            WHERE a.attendanceDate = :date
              AND a.status IN (com.hrm.payroll.enums.AttendanceStatus.PRESENT,
                               com.hrm.payroll.enums.AttendanceStatus.HALF_DAY)
            """)
    long countPresentOn(@Param("date") LocalDate date);

    // Present (full or half day) per date, for the dashboard chart
    @Query("""
            SELECT a.attendanceDate, COUNT(a) FROM Attendance a
            WHERE a.attendanceDate BETWEEN :from AND :to
              AND a.status IN (com.hrm.payroll.enums.AttendanceStatus.PRESENT,
                               com.hrm.payroll.enums.AttendanceStatus.HALF_DAY)
            GROUP BY a.attendanceDate
            """)
    List<Object[]> countPresentByDate(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
