package com.hrm.payroll.repository;

import com.hrm.payroll.entity.Conversation;
import com.hrm.payroll.enums.*;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.*;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {
    Optional<Conversation> findByDirectKey(String directKey);

    /** Locks the row, so two people rotating a key or starting a call are handled one at a time. */
    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Conversation c where c.id = :id")
    Optional<Conversation> lockById(@Param("id") Long id);

    @Query("""
            select c from Conversation c where c.id in
              (select m.conversationId from ConversationMember m where m.userId = :userId and m.leftAt is null)
            order by c.lastMessageAt desc""")
    List<Conversation> findForUser(@Param("userId") Long userId);
}
