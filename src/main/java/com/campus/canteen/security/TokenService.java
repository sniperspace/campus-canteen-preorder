package com.campus.canteen.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;

/**
 * Compact HMAC-signed bearer token: base64url(userId:role:expiryEpoch) + "." + base64url(hmac).
 * Signed, so the client cannot change its userId or role.
 */
@Service
public class TokenService {

    private final byte[] secret;
    private final long ttlSeconds;

    public TokenService(@Value("${app.token.secret}") String secret,
                        @Value("${app.token.hours:12}") long hours) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.ttlSeconds = hours * 3600;
    }

    public record Claims(Long userId, String role) {}

    public String issue(Long userId, String role) {
        long exp = Instant.now().getEpochSecond() + ttlSeconds;
        String payload = userId + ":" + role + ":" + exp;
        String body = b64(payload.getBytes(StandardCharsets.UTF_8));
        return body + "." + b64(hmac(body));
    }

    public Claims verify(String token) {
        if (token == null) return null;
        int dot = token.indexOf('.');
        if (dot <= 0) return null;
        String body = token.substring(0, dot);
        String sig = token.substring(dot + 1);
        if (!java.security.MessageDigest.isEqual(b64(hmac(body)).getBytes(StandardCharsets.UTF_8),
                                                sig.getBytes(StandardCharsets.UTF_8))) return null;
        try {
            String payload = new String(Base64.getUrlDecoder().decode(body), StandardCharsets.UTF_8);
            String[] parts = payload.split(":");
            if (parts.length != 3) return null;
            long exp = Long.parseLong(parts[2]);
            if (Instant.now().getEpochSecond() > exp) return null;
            return new Claims(Long.parseLong(parts[0]), parts[1]);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private byte[] hmac(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String b64(byte[] b) { return Base64.getUrlEncoder().withoutPadding().encodeToString(b); }
}
