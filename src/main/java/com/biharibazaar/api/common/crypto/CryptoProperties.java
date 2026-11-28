package com.biharibazaar.api.common.crypto;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param dataEncryptionKey base64-encoded 256-bit AES key for field-level encryption (DATA_ENCRYPTION_KEY)
 */
@Validated
@ConfigurationProperties(prefix = "app.crypto")
public record CryptoProperties(@NotBlank String dataEncryptionKey) {
}
