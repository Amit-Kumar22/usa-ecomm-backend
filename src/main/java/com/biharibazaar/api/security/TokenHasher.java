package com.biharibazaar.api.security;

import com.biharibazaar.api.auth.config.AuthProperties;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Generates high-entropy opaque tokens and one-time codes, and hashes them with HMAC-SHA256 keyed by
 * {@code app.auth.token-hash-secret} before storage. A database leak therefore reveals no usable
 * refresh tokens, reset links or OTPs, and short OTPs cannot be brute-forced offline without the key.
 */
@Component
public class TokenHasher {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final int OPAQUE_TOKEN_BYTES = 32;

    private final SecretKeySpec key;
    private final SecureRandom secureRandom = new SecureRandom();

    public TokenHasher(AuthProperties authProperties) {
        this.key = new SecretKeySpec(authProperties.tokenHashSecret().getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM);
    }

    /**
     * @return a URL-safe random token with 256 bits of entropy
     */
    public String newOpaqueToken() {
        byte[] bytes = new byte[OPAQUE_TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * @return a zero-padded numeric code of {@code digits} length
     */
    public String newNumericCode(int digits) {
        int bound = (int) Math.pow(10, digits);
        return String.format("%0" + digits + "d", secureRandom.nextInt(bound));
    }

    /**
     * @return lower-case hex HMAC-SHA256 of {@code value}, 64 characters
     */
    public String hash(String value) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HMAC-SHA256 is not available", ex);
        }
    }

    /**
     * Constant-time comparison of a candidate value against a stored hash.
     */
    public boolean matches(String candidate, String expectedHash) {
        byte[] actual = hash(candidate).getBytes(StandardCharsets.US_ASCII);
        byte[] expected = expectedHash.getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(actual, expected);
    }
}
