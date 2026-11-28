package com.biharibazaar.api.security;

import com.biharibazaar.api.security.password.PasswordPolicy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordPolicyTest {

    @ParameterizedTest
    @ValueSource(strings = {"S3cure!Passw0rd", "Thekua#2026batch", "Ünïcødé!Pass9w"})
    void acceptsStrongPasswords(String password) {
        assertThat(PasswordPolicy.violations(password)).isEmpty();
    }

    @Test
    void reportsEachMissingRequirement() {
        assertThat(PasswordPolicy.violations("short")).anyMatch(v -> v.contains("between 10 and 64"));
        assertThat(PasswordPolicy.violations("alllowercase1!")).anyMatch(v -> v.contains("upper-case"));
        assertThat(PasswordPolicy.violations("ALLUPPERCASE1!")).anyMatch(v -> v.contains("lower-case"));
        assertThat(PasswordPolicy.violations("NoDigitsHere!")).anyMatch(v -> v.contains("digit"));
        assertThat(PasswordPolicy.violations("NoSymbols1234")).anyMatch(v -> v.contains("symbol"));
        assertThat(PasswordPolicy.violations(" Leading!Space1")).anyMatch(v -> v.contains("whitespace"));
        assertThat(PasswordPolicy.violations(null)).containsExactly("Password is required");
    }

    @Test
    void rejectsCommonPasswordsCaseInsensitively() {
        assertThat(PasswordPolicy.violations("Password123!")).anyMatch(v -> v.contains("too common"));
    }

    @Test
    void rejectsPasswordsBeyondBcryptByteLimit() {
        String multiByte = "Aa1!" + "€".repeat(30);
        assertThat(PasswordPolicy.violations(multiByte)).anyMatch(v -> v.contains("too long"));
    }
}
