package com.hrm.payroll.repository;

import com.hrm.payroll.entity.Call;
import com.hrm.payroll.enums.*;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.*;

public interface CallRepository extends JpaRepository<Call, Long> {
    Optional<Call> findByConversationIdAndStatusNot(Long conversationId, CallStatus status);

    List<Call> findByStatusNot(CallStatus status);

    @Query("""
            select c from Call c where c.status <> com.hrm.payroll.enums.CallStatus.ENDED
              and c.id in (select p.callId from CallParticipant p where p.userId = :userId)""")
    List<Call> findLiveForUser(@Param("userId") Long userId);

    @Query("""
            select c from Call c where c.id in (select p.callId from CallParticipant p where p.userId = :userId)
            order by c.id desc""")
    Page<Call> findHistory(@Param("userId") Long userId, Pageable pageable);
}
