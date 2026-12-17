package com.hrm.payroll.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The LiveKit media server. Calls are off until a key and a secret are given.
 *
 * @param apiUrl    where this backend reaches LiveKit, for example http://livekit:7880
 * @param publicUrl where browsers reach it; empty means "/livekit" on the site's own address
 */
@ConfigurationProperties("livekit")
public record LiveKitProperties(String apiKey, String apiSecret, String apiUrl, String publicUrl) {

    public boolean enabled() {
        return apiKey != null && !apiKey.isBlank() && apiSecret != null && !apiSecret.isBlank();
    }
}
