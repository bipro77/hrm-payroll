package com.hrm.payroll.service;

import com.hrm.payroll.dto.ContactDetails;
import com.hrm.payroll.dto.ProfileResponse;

/** What a user can see and change about themselves. */
public interface ProfileService {

    ProfileResponse getProfile(String username);

    ProfileResponse updateContact(String username, ContactDetails contact);
}
