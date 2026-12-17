package com.hrm.payroll.repository;

import com.hrm.payroll.entity.CallParticipant;
import com.hrm.payroll.enums.*;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.*;

public interface CallParticipantRepository extends JpaRepository<CallParticipant, Long> {
    List<CallParticipant> findByCallId(Long callId);

    List<CallParticipant> findByCallIdIn(Collection<Long> callIds);
}
