package com.biharibazaar.api.security.password;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The platform password policy, used both by the {@link StrongPassword} constraint and by code paths
 * that receive passwords outside a request body (bootstrap admin).
 *
 * <p>10 to 64 characters, at most 72 UTF-8 bytes (the BCrypt input limit), with upper case, lower case,
 * a digit and a symbol, no leading or trailing whitespace, and not one of a small list of
 * well-known passwords.
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 10;
    public static final int MAX_LENGTH = 64;
    private static final int BCRYPT_MAX_BYTES = 72;

    private static final Set<String> COMMON_PASSWORDS = Set.of(
            "password1!", "password123!", "p@ssw0rd123", "qwerty123!", "welcome123!", "letmein123!",
            "admin@1234", "iloveyou1!", "changeme123!", "abc@123456");

    private PasswordPolicy() {
    }

    /**
     * @return human-readable violations; empty when the password is acceptable
     */
    public static List<String> violations(String password) {
        List<String> violations = new ArrayList<>();
        if (password == null || password.isEmpty()) {
            violations.add("Password is required");
            return violations;
        }
        int length = password.codePointCount(0, password.length());
        if (length < MIN_LENGTH || length > MAX_LENGTH) {
            violations.add("Password must be between " + MIN_LENGTH + " and " + MAX_LENGTH + " characters");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            violations.add("Password is too long");
        }
        if (!password.equals(password.strip())) {
            violations.add("Password must not start or end with whitespace");
        }
        if (password.chars().noneMatch(Character::isUpperCase)) {
            violations.add("Password must contain an upper-case letter");
        }
        if (password.chars().noneMatch(Character::isLowerCase)) {
            violations.add("Password must contain a lower-case letter");
        }
        if (password.chars().noneMatch(Character::isDigit)) {
            violations.add("Password must contain a digit");
        }
        if (password.chars().allMatch(ch -> Character.isLetterOrDigit(ch) || Character.isWhitespace(ch))) {
            violations.add("Password must contain a symbol");
        }
        if (COMMON_PASSWORDS.contains(password.toLowerCase(Locale.ROOT))) {
            violations.add("Password is too common");
        }
        return violations;
    }

    public static boolean isAcceptable(String password) {
        return violations(password).isEmpty();
    }
}
