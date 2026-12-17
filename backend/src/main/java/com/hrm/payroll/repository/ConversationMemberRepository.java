package com.hrm.payroll.repository;

import com.hrm.payroll.entity.ConversationMember;
import com.hrm.payroll.enums.*;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.*;

public interface ConversationMemberRepository extends JpaRepository<ConversationMember, Long> {
    Optional<ConversationMember> findByConversationIdAndUserId(Long conversationId, Long userId);

    List<ConversationMember> findByConversationIdAndLeftAtIsNull(Long conversationId);

    List<ConversationMember> findByConversationIdInAndLeftAtIsNull(Collection<Long> conversationIds);
}
