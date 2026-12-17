package com.hrm.payroll.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Web Push (VAPID) keys, both Base64url. Push notifications are off until both are given.
 *
 * @param subject how a push service can reach the operator: a mailto: or https: address
 */
@ConfigurationProperties("push")
public record PushProperties(String publicKey, String privateKey, String subject) {

    public boolean enabled() {
        return publicKey != null && !publicKey.isBlank() && privateKey != null && !privateKey.isBlank();
    }
}
