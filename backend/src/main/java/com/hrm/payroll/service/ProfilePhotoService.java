package com.hrm.payroll.service;

import java.util.Optional;

/** A user's own profile picture. */
public interface ProfilePhotoService {

    Optional<byte[]> find(String username);

    /** Checks the upload, turns it into a small square JPEG and saves that in place of any old one. */
    void save(String username, byte[] upload);

    void delete(String username);
}
