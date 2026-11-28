package com.biharibazaar.api.media;

import com.biharibazaar.api.media.domain.MediaContentType;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class MediaContentTypeTest {

    @Test
    void detectsBySignature() {
        assertThat(MediaContentType.detect(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0}))
                .contains(MediaContentType.JPEG);
        assertThat(MediaContentType.detect(new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A}))
                .contains(MediaContentType.PNG);
        assertThat(MediaContentType.detect("RIFF\0\0\0\0WEBPVP8 ".getBytes(StandardCharsets.ISO_8859_1)))
                .contains(MediaContentType.WEBP);
    }

    @Test
    void rejectsEverythingElse() {
        assertThat(MediaContentType.detect("GIF89a".getBytes(StandardCharsets.US_ASCII))).isEmpty();
        assertThat(MediaContentType.detect("<svg xmlns=".getBytes(StandardCharsets.US_ASCII))).isEmpty();
        assertThat(MediaContentType.detect("RIFF\0\0\0\0WAVE".getBytes(StandardCharsets.ISO_8859_1))).isEmpty();
        assertThat(MediaContentType.detect(new byte[]{(byte) 0xFF})).isEmpty();
        assertThat(MediaContentType.detect(null)).isEmpty();
    }

    @Test
    void mapsMimeTypes() {
        assertThat(MediaContentType.fromMimeType("IMAGE/WEBP")).contains(MediaContentType.WEBP);
        assertThat(MediaContentType.fromMimeType("image/gif")).isEmpty();
    }
}
