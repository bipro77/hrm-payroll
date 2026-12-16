package com.hrm.payroll.service;

import com.hrm.payroll.dto.ChatAvailability;
import com.hrm.payroll.dto.ChatResponse;

/** Answers a fixed set of read-only questions asked in everyday words. */
public interface ChatService {

    ChatAvailability availability(String username);

    ChatResponse ask(String username, String question);
}
