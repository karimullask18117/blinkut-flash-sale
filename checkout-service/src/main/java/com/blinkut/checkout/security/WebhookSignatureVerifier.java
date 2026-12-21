package com.blinkut.checkout.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Component
public class WebhookSignatureVerifier {
    @Value("${WEBHOOK_SECRET:whsec_aiopen_r2_test}")
    private String secret;

    public boolean verify(String header, String rawBody) {
        if (header == null || rawBody == null) return false;
        String timestamp = null, sig = null;
        for (String part : header.split(",")) {
            String p = part.trim();
            if (p.startsWith("t-") || p.startsWith("t=")) timestamp = p.substring(2);
            if (p.startsWith("v1-") || p.startsWith("v1=")) sig = p.substring(3);
        }
        if (timestamp == null || sig == null) return false;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal((timestamp + "." + rawBody).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : digest) hex.append(String.format("%02x", b));
            return MessageDigest.isEqual(hex.toString().getBytes(StandardCharsets.UTF_8),
                    sig.toLowerCase().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) { return false; }
    }
}
