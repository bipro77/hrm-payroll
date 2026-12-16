package com.hrm.payroll.controller;

import com.hrm.payroll.dto.ContactDetails;
import com.hrm.payroll.dto.ProfileResponse;
import com.hrm.payroll.service.ProfilePhotoService;
import com.hrm.payroll.service.ProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/** The signed-in user's own profile. There is no id in any path: nobody else's can be reached here. */
@RestController
@RequestMapping("/api/profile")
@RequiredArgsConstructor
public class ProfileController {

    private final ProfileService profileService;
    private final ProfilePhotoService photoService;

    @GetMapping
    public ProfileResponse getProfile(Authentication authentication) {
        return profileService.getProfile(authentication.getName());
    }

    @PutMapping("/contact")
    public ProfileResponse updateContact(@Valid @RequestBody ContactDetails contact,
                                         Authentication authentication) {
        return profileService.updateContact(authentication.getName(), contact);
    }

    /** The picture, or no content when none was chosen. */
    @GetMapping("/photo")
    public ResponseEntity<byte[]> getPhoto(Authentication authentication) {
        return photoService.find(authentication.getName())
                .map(image -> ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).body(image))
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PutMapping(path = "/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Void> savePhoto(@RequestPart("file") MultipartFile file,
                                          Authentication authentication) throws IOException {
        photoService.save(authentication.getName(), file.getBytes());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/photo")
    public ResponseEntity<Void> deletePhoto(Authentication authentication) {
        photoService.delete(authentication.getName());
        return ResponseEntity.noContent().build();
    }
}
