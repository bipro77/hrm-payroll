package com.hrm.payroll.controller;

import com.hrm.payroll.dto.ContactDetails;
import com.hrm.payroll.dto.ProfileResponse;
import com.hrm.payroll.service.ProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in user's own profile. There is no id in any path: nobody else's can be reached here. */
@RestController
@RequestMapping("/api/profile")
@RequiredArgsConstructor
public class ProfileController {

    private final ProfileService profileService;

    @GetMapping
    public ProfileResponse getProfile(Authentication authentication) {
        return profileService.getProfile(authentication.getName());
    }

    @PutMapping("/contact")
    public ProfileResponse updateContact(@Valid @RequestBody ContactDetails contact,
                                         Authentication authentication) {
        return profileService.updateContact(authentication.getName(), contact);
    }
}
