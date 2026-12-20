package com.atomsai.callcenter.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class SignatureValidator {

    private static final Pattern SIGNATURE_PATTERN = Pattern.compile("^sha256=[a-fA-F0-9]{64}$");
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final byte[] secret;

    public SignatureValidator(@Value("${app.webhook.secret:}") String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("WEBHOOK_SECRET must be configured");
        }
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }

    public boolean isValid(byte[] rawBody, String signature) {
        if (rawBody == null || signature == null ||
                !SIGNATURE_PATTERN.matcher(signature).matches()) {
            return false;
        }

        byte[] providedDigest = HexFormat.of().parseHex(signature.substring("sha256=".length()));
        byte[] expectedDigest = calculateDigest(rawBody);
        return MessageDigest.isEqual(expectedDigest, providedDigest);
    }

    private byte[] calculateDigest(byte[] rawBody) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret, HMAC_ALGORITHM));
            return mac.doFinal(rawBody);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HMAC-SHA256 is unavailable", exception);
        }
    }
}
