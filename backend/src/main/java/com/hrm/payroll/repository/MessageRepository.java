package com.hrm.payroll.repository;

import com.hrm.payroll.entity.Message;
import com.hrm.payroll.enums.*;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.*;

public interface MessageRepository extends JpaRepository<Message, Long> {
    List<Message> findByConversationIdAndIdLessThanOrderByIdDesc(Long conversationId, Long id, Limit limit);

    Optional<Message> findFirstByConversationIdOrderByIdDesc(Long conversationId);

    boolean existsByAttachmentId(UUID attachmentId);

    @Query("""
            select m.conversationId, count(m) from Message m, ConversationMember cm
            where cm.conversationId = m.conversationId and cm.userId = :userId and cm.leftAt is null
              and m.id > cm.lastReadMessageId and m.senderId <> :userId and m.deletedAt is null
              and m.createdAt >= cm.joinedAt
            group by m.conversationId""")
    List<Object[]> countUnread(@Param("userId") Long userId);
}
