package com.biharibazaar.api.media.domain;

import java.util.Arrays;
import java.util.Optional;

/**
 * Accepted image formats. The real type is detected from the file's leading bytes; the declared
 * Content-Type and file name are never trusted.
 */
public enum MediaContentType {
    JPEG("image/jpeg", "jpg"),
    PNG("image/png", "png"),
    WEBP("image/webp", "webp");

    public static final int SIGNATURE_BYTES = 12;

    private final String mimeType;
    private final String extension;

    MediaContentType(String mimeType, String extension) {
        this.mimeType = mimeType;
        this.extension = extension;
    }

    public String mimeType() {
        return mimeType;
    }

    public String extension() {
        return extension;
    }

    public static Optional<MediaContentType> fromMimeType(String mimeType) {
        return Arrays.stream(values()).filter(type -> type.mimeType.equalsIgnoreCase(mimeType)).findFirst();
    }

    /**
     * Detects JPEG ({@code FF D8 FF}), PNG ({@code 89 50 4E 47 0D 0A 1A 0A}) and WebP
     * ({@code RIFF....WEBP}) from the first bytes of a file.
     */
    public static Optional<MediaContentType> detect(byte[] head) {
        if (head == null) {
            return Optional.empty();
        }
        if (startsWith(head, 0xFF, 0xD8, 0xFF)) {
            return Optional.of(JPEG);
        }
        if (startsWith(head, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) {
            return Optional.of(PNG);
        }
        if (head.length >= 12 && startsWith(head, 'R', 'I', 'F', 'F')
                && head[8] == 'W' && head[9] == 'E' && head[10] == 'B' && head[11] == 'P') {
            return Optional.of(WEBP);
        }
        return Optional.empty();
    }

    private static boolean startsWith(byte[] data, int... signature) {
        if (data.length < signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if ((data[i] & 0xFF) != signature[i]) {
                return false;
            }
        }
        return true;
    }
}
