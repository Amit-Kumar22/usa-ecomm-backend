package com.biharibazaar.api.common.crypto;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FieldEncryptorTest {

    private static final String KEY = Base64.getEncoder().encodeToString(new byte[32]);
    private final FieldEncryptor encryptor = new FieldEncryptor(new CryptoProperties(KEY));

    @Test
    void roundTripsWithFreshIvEachTime() {
        String first = encryptor.encrypt("30123456789");
        String second = encryptor.encrypt("30123456789");

        assertThat(first).startsWith("v1:").isNotEqualTo(second).doesNotContain("30123456789");
        assertThat(encryptor.decrypt(first)).isEqualTo("30123456789");
        assertThat(encryptor.decrypt(second)).isEqualTo("30123456789");
        assertThat(encryptor.encrypt(null)).isNull();
    }

    @Test
    void detectsTamperingAndWrongKey() {
        String value = encryptor.encrypt("secret");
        char[] chars = value.toCharArray();
        chars[10] = chars[10] == 'A' ? 'B' : 'A';
        assertThatThrownBy(() -> encryptor.decrypt(new String(chars))).isInstanceOf(IllegalStateException.class);

        byte[] other = new byte[32];
        other[0] = 1;
        FieldEncryptor otherKey = new FieldEncryptor(new CryptoProperties(Base64.getEncoder().encodeToString(other)));
        assertThatThrownBy(() -> otherKey.decrypt(value)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void requiresA256BitKey() {
        assertThatThrownBy(() -> new FieldEncryptor(new CryptoProperties(Base64.getEncoder().encodeToString(new byte[16]))))
                .hasMessageContaining("32 bytes");
        assertThatThrownBy(() -> new FieldEncryptor(new CryptoProperties("not base64!"))).hasMessageContaining("base64");
    }
}
