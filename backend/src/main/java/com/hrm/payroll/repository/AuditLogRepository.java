package com.hrm.payroll.repository;

import com.hrm.payroll.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

/**
 * Specifications are used for filtering so optional filters never bind a null
 * parameter into a typed JPQL comparison (which PostgreSQL rejects).
 */
@Repository
public interface AuditLogRepository
        extends JpaRepository<AuditLog, Long>, JpaSpecificationExecutor<AuditLog> {
}
