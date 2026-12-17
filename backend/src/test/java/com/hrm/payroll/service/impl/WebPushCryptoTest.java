package com.hrm.payroll.service.impl;

import org.junit.jupiter.api.Test;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class WebPushCryptoTest {

    /** Decrypts the way a browser does (RFC 8291), so a mistake in the sender cannot go unnoticed. */
    @Test
    void theSubscribingBrowserCanReadTheMessage() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair browser = generator.generateKeyPair();
        byte[] browserPublic = WebPushCrypto.encode((ECPublicKey) browser.getPublic());
        byte[] auth = "0123456789abcdef".getBytes(StandardCharsets.US_ASCII);

        ByteBuffer body = ByteBuffer.wrap(WebPushCrypto.encrypt(
                "hello".getBytes(StandardCharsets.UTF_8), browserPublic, auth));
        byte[] salt = new byte[16];
        body.get(salt);
        assertThat(body.getInt()).isEqualTo(4096);
        byte[] senderPublic = new byte[body.get()];
        body.get(senderPublic);
        byte[] encrypted = new byte[body.remaining()];
        body.get(encrypted);

        KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
        agreement.init(browser.getPrivate());
        agreement.doPhase(WebPushCrypto.publicKey(senderPublic), true);
        ByteBuffer info = ByteBuffer.allocate(14 + 65 + 65)
                .put("WebPush: info\0".getBytes(StandardCharsets.US_ASCII)).put(browserPublic).put(senderPublic);
        byte[] ikm = WebPushCrypto.hkdf(auth, agreement.generateSecret(), info.array(), 32);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,
                new SecretKeySpec(WebPushCrypto.hkdf(salt, ikm,
                        "Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII), 16), "AES"),
                new GCMParameterSpec(128, WebPushCrypto.hkdf(salt, ikm,
                        "Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII), 12)));
        byte[] plain = cipher.doFinal(encrypted);

        assertThat(plain[plain.length - 1]).isEqualTo((byte) 2);
        assertThat(new String(Arrays.copyOf(plain, plain.length - 1), StandardCharsets.UTF_8)).isEqualTo("hello");
    }

    @Test
    void onlyBrowserPushServicesAreAccepted() {
        assertThat(PushServiceImpl.isPushService("https://fcm.googleapis.com/fcm/send/abc")).isTrue();
        assertThat(PushServiceImpl.isPushService("https://web.push.apple.com/abc")).isTrue();
        assertThat(PushServiceImpl.isPushService("http://fcm.googleapis.com/x")).isFalse();
        assertThat(PushServiceImpl.isPushService("https://fcm.googleapis.com.evil.test/x")).isFalse();
        assertThat(PushServiceImpl.isPushService("https://backend:8080/x")).isFalse();
    }
}
