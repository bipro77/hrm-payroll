package com.hrm.payroll.service;

import com.hrm.payroll.dto.PushDtos.PushConfig;
import com.hrm.payroll.dto.PushDtos.SubscribeRequest;

import java.util.Collection;

public interface PushService {

    PushConfig config();

    void subscribe(String username, SubscribeRequest request);

    void unsubscribe(String username, String endpoint);

    /** Best effort and asynchronous. Never carries message text: the server does not have it. */
    void notify(Collection<Long> userIds, String type, String title, String body);
}
