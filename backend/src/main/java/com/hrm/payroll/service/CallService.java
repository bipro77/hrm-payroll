package com.hrm.payroll.service;

import com.hrm.payroll.dto.CallDtos.CallResponse;
import com.hrm.payroll.dto.CallDtos.JoinResponse;
import com.hrm.payroll.dto.CallDtos.StartCallRequest;
import com.hrm.payroll.dto.PagedResponse;

import java.util.List;

public interface CallService {

    /** Starts a call, or joins the one already running in the conversation. */
    JoinResponse start(String username, StartCallRequest request);

    JoinResponse join(String username, Long callId);

    void decline(String username, Long callId);

    void leave(String username, Long callId);

    List<CallResponse> live(String username);

    PagedResponse<CallResponse> history(String username, int page, int size);

    /** Takes a person who left or was removed from a group out of its live call. */
    void removeFromLiveCall(Long conversationId, Long userId);
}
