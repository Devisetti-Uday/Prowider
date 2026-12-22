package com.prowider.service;

import com.prowider.config.AppProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
public class HmacSignatureService {

    private static final String HMAC_SHA256 = "HmacSHA256";
    private final AppProperties properties;

    public String computeSignature(String rawPayload) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            SecretKeySpec keySpec = new SecretKeySpec(
                    properties.getWebhookSecret().getBytes(StandardCharsets.UTF_8),
                    HMAC_SHA256
            );
            mac.init(keySpec);
            byte[] digest = mac.doFinal(rawPayload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256 signature", ex);
        }
    }

    /**
     * Constant-time comparison to prevent timing side-channel attacks.
     */
    public boolean verifySignature(String rawPayload, String providedSignature) {
        if (providedSignature == null || providedSignature.isBlank()) {
            return false;
        }
        String normalizedProvided = providedSignature.trim();
        if (normalizedProvided.startsWith("sha256=")) {
            normalizedProvided = normalizedProvided.substring("sha256=".length());
        }
        String expected = computeSignature(rawPayload);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                normalizedProvided.toLowerCase().getBytes(StandardCharsets.UTF_8)
        );
    }

    public boolean verifyAdminKey(String providedKey) {
        if (providedKey == null || providedKey.isBlank()) {
            return false;
        }
        return MessageDigest.isEqual(
                properties.getAdminTestKey().getBytes(StandardCharsets.UTF_8),
                providedKey.trim().getBytes(StandardCharsets.UTF_8)
        );
    }
}
