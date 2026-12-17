package com.hrm.payroll.repository;

import com.hrm.payroll.entity.ConversationKey;
import com.hrm.payroll.enums.*;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.*;

public interface ConversationKeyRepository extends JpaRepository<ConversationKey, Long> {
    List<ConversationKey> findByConversationIdAndUserId(Long conversationId, Long userId);

    List<ConversationKey> findByConversationIdAndKeyVersion(Long conversationId, int keyVersion);
}
