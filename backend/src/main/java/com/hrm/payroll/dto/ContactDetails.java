package com.hrm.payroll.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The only part of an employee record its owner may change. Anything else sent with it, such as
 * a salary or a role, has nowhere to go. Empty values clear a field.
 */
public record ContactDetails(
        @Pattern(regexp = ContactDetails.PHONE, message = ContactDetails.PHONE_MESSAGE)
        String phone,

        @Size(max = 255, message = "Address cannot exceed 255 characters")
        String address,

        @Size(max = 100, message = "Name cannot exceed 100 characters")
        String emergencyContactName,

        @Pattern(regexp = ContactDetails.PHONE, message = ContactDetails.PHONE_MESSAGE)
        String emergencyContactPhone) {

    static final String PHONE = "^(\\+?[0-9 ()-]{6,20})?$";
    static final String PHONE_MESSAGE =
            "Use 6 to 20 digits; spaces, brackets, dashes and a leading + are allowed";
}
