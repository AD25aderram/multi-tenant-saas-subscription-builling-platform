package com.example.JEE.integration.stripe;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class StripeWebhookSignatureVerifier {
    private static final long SIGNATURE_TOLERANCE_SECONDS = 300;
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final String webhookSecret;

    public StripeWebhookSignatureVerifier(
            @Value("${app.stripe.webhook-secret:}") String webhookSecret) {
        this.webhookSecret = webhookSecret;
    }

    public void verify(byte[] payload, String signatureHeader) {
        if (webhookSecret == null || webhookSecret.isBlank()) {
            throw new IllegalStateException("Stripe webhook signing secret is not configured");
        }
        if (payload == null || signatureHeader == null) {
            throw new StripeWebhookSignatureException();
        }

        String timestampValue = null;
        List<String> signatures = new ArrayList<>();
        for (String item : signatureHeader.split(",")) {
            String[] parts = item.trim().split("=", 2);
            if (parts.length != 2) {
                continue;
            }
            if ("t".equals(parts[0])) {
                timestampValue = parts[1];
            } else if ("v1".equals(parts[0])) {
                signatures.add(parts[1]);
            }
        }

        long timestamp;
        try {
            timestamp = Long.parseLong(timestampValue);
        } catch (NumberFormatException | NullPointerException exception) {
            throw new StripeWebhookSignatureException();
        }

        long now = Instant.now().getEpochSecond();
        if (timestamp < now - SIGNATURE_TOLERANCE_SECONDS
                || timestamp > now + SIGNATURE_TOLERANCE_SECONDS
                || signatures.isEmpty()) {
            throw new StripeWebhookSignatureException();
        }

        byte[] expectedSignature = calculateSignature(timestamp, payload);
        for (String signature : signatures) {
            byte[] candidate = decodeHex(signature);
            if (candidate != null && MessageDigest.isEqual(expectedSignature, candidate)) {
                return;
            }
        }
        throw new StripeWebhookSignatureException();
    }

    private byte[] calculateSignature(long timestamp, byte[] payload) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(
                    webhookSecret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            byte[] prefix = (timestamp + ".").getBytes(StandardCharsets.US_ASCII);
            byte[] signedPayload = new byte[prefix.length + payload.length];
            System.arraycopy(prefix, 0, signedPayload, 0, prefix.length);
            System.arraycopy(payload, 0, signedPayload, prefix.length, payload.length);
            return mac.doFinal(signedPayload);
        } catch (NoSuchAlgorithmException | InvalidKeyException exception) {
            throw new IllegalStateException("Unable to verify Stripe webhook signature", exception);
        }
    }

    private byte[] decodeHex(String value) {
        if (value.length() != 64) {
            return null;
        }
        byte[] decoded = new byte[value.length() / 2];
        for (int i = 0; i < decoded.length; i++) {
            int high = Character.digit(value.charAt(i * 2), 16);
            int low = Character.digit(value.charAt(i * 2 + 1), 16);
            if (high < 0 || low < 0) {
                return null;
            }
            decoded[i] = (byte) ((high << 4) + low);
        }
        return decoded;
    }
}
