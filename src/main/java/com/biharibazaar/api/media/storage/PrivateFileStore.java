package com.biharibazaar.api.media.storage;

import com.biharibazaar.api.common.crypto.FieldEncryptor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Keeps private files (invoices, customers' photos) in the media storage, whose files can be public.
 * Contents are encrypted with AES-256-GCM and tied to their random key, so a leaked URL shows nothing and
 * files cannot be swapped. Only API endpoints that check permissions may call {@link #read}.
 */
@Component
@RequiredArgsConstructor
public class PrivateFileStore {

    private static final int MAX_STORED_BYTES = 16 * 1024 * 1024;

    private final MediaStorageService storage;
    private final FieldEncryptor encryptor;
    private final Clock clock;

    /**
     * @return the key to save in the database
     */
    public String save(byte[] content) {
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        String key = "private/%d/%02d/%s.bin".formatted(today.getYear(), today.getMonthValue(), UUID.randomUUID());
        byte[] encrypted = encryptor.encryptBytes(content, key);
        if (encrypted.length > MAX_STORED_BYTES) {
            throw new IllegalArgumentException("The file is too large");
        }
        storage.put(key, "application/octet-stream", new ByteArrayInputStream(encrypted), encrypted.length);
        return key;
    }

    public byte[] read(String key) {
        return encryptor.decryptBytes(storage.readHead(key, MAX_STORED_BYTES), key);
    }

    /**
     * For files whose database row could not be saved.
     */
    public void delete(String key) {
        storage.delete(key);
    }
}
