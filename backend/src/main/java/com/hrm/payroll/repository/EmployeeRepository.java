package com.hrm.payroll.repository;

import com.hrm.payroll.entity.Employee;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Repository interface for Employee entity.
 *
 * Responsibilities:
 * - Provides CRUD operations via JpaRepository
 * - Handles employee-related database queries
 *
 * Notes:
 * - Spring Data JPA auto-generates implementations for derived query methods
 * - Optimized with indexing (e.g., email, department, salary if indexed)
 */
public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    /**
     * Loads an employee and locks the row until the surrounding transaction ends.
     *
     * Used when a leave is applied for: the overlap and balance checks read data and then insert,
     * so two requests at the same moment could both pass. Taking this lock first makes the second
     * request wait, then see the first one's leave.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Employee e WHERE e.id = :id")
    Optional<Employee> findByIdForUpdate(@Param("id") Long id);

    /**
     * Find employee by email (unique field).
     *
     * Use Case:
     * - Employee lookup
     * - Prevent duplicate registration
     *
     * Performance:
     * - Optimized if 'email' column is indexed/unique
     *
     * @param email employee email
     * @return Optional<Employee>
     */
    Optional<Employee> findByEmail(String email);

    /** Employees with no attendance record on the given day. */
    @org.springframework.data.jpa.repository.Query("""
            SELECT e FROM Employee e
            WHERE NOT EXISTS (
                SELECT 1 FROM Attendance a
                WHERE a.employee = e AND a.attendanceDate = :date)
            """)
    java.util.List<Employee> findWithoutAttendanceOn(
            @org.springframework.data.repository.query.Param("date") java.time.LocalDate date);

    /**
     * Check if employee exists by email.
     *
     * Use Case:
     * - Validation before create (avoid duplicates)
     *
     * Performance:
     * - Faster than fetching full entity (uses EXISTS query)
     *
     * @param email employee email
     * @return true if exists, false otherwise
     */
    boolean existsByEmail(String email);

    /**
     * Find employees by department.
     *
     * Use Case:
     * - Department-wise listing (HR dashboard)
     *
     * @param department department name
     * @return list of employees
     */
    List<Employee> findByDepartment(String department);

    /**
     * Find employees with salary greater than given value.
     *
     * Use Case:
     * - Payroll filtering
     * - High-salary reporting
     *
     * @param salary minimum salary
     * @return list of employees
     */
    List<Employee> findBySalaryGreaterThan(Double salary);

    /**
     * Find employees by department with pagination.
     *
     * Use Case:
     * - Large dataset handling (UI table / dashboard)
     *
     * Performance:
     * - Prevents loading entire table into memory
     *
     * @param department department name
     * @param pageable pagination + sorting config
     * @return paginated employee result
     */
    Page<Employee> findByDepartment(String department, Pageable pageable);

    /**
     * Find employees by department and salary threshold.
     *
     * Use Case:
     * - Advanced filtering (HR analytics)
     *
     * @param department department name
     * @param salary minimum salary
     * @return filtered employee list
     */
    List<Employee> findByDepartmentAndSalaryGreaterThan(String department, Double salary);

    /** The org chart: names, titles and who reports to whom, and nothing private. */
    @Query("""
            SELECT new com.hrm.payroll.dto.OrgNode(e.id, e.name, e.designation, e.department, m.id)
            FROM Employee e LEFT JOIN e.manager m
            ORDER BY e.name, e.id
            """)
    List<com.hrm.payroll.dto.OrgNode> findOrgNodes();

    /** Matches part of the name, email or department, ignoring case. */
    Page<Employee> findByNameContainingIgnoreCaseOrEmailContainingIgnoreCaseOrDepartmentContainingIgnoreCase(
            String name, String email, String department, Pageable pageable);
}
