package com.biharibazaar.api.media.storage;

import com.biharibazaar.api.security.TokenHasher;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Stores media on the local file system for development. Files are served by the application under
 * {@code /media/**}. Pre-signed uploads point at {@code PUT /api/v1/public/media/local-uploads}, which
 * accepts the upload only with a valid, unexpired HMAC signature, mirroring S3 pre-signed URLs.
 */
public class LocalDiskMediaStorageService implements MediaStorageService {

    public static final String UPLOAD_PATH = "/api/v1/public/media/local-uploads";
    private static final Pattern SAFE_KEY = Pattern.compile("^[a-z0-9][a-z0-9/._-]{0,254}$");

    private final Path root;
    private final String uploadBaseUrl;
    private final TokenHasher tokenHasher;
    private final Clock clock;

    public LocalDiskMediaStorageService(Path root, String uploadBaseUrl, TokenHasher tokenHasher, Clock clock) {
        this.root = root.toAbsolutePath().normalize();
        this.uploadBaseUrl = uploadBaseUrl;
        this.tokenHasher = tokenHasher;
        this.clock = clock;
        try {
            Files.createDirectories(this.root);
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot create media directory " + this.root, ex);
        }
    }

    public Path root() {
        return root;
    }

    @Override
    public void put(String key, String contentType, InputStream data, long contentLength) {
        Path target = resolve(key);
        try {
            Files.createDirectories(target.getParent());
            Path temp = Files.createTempFile(target.getParent(), ".upload-", ".tmp");
            long written;
            try (OutputStream out = Files.newOutputStream(temp)) {
                written = data.transferTo(out);
            }
            if (written != contentLength) {
                Files.deleteIfExists(temp);
                throw new IllegalArgumentException("Expected " + contentLength + " bytes but received " + written);
            }
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException ex) {
            throw new MediaStorageException("Could not store media file", ex);
        }
    }

    @Override
    public PresignedUpload presignPut(String key, String contentType, long contentLength, Duration ttl) {
        resolve(key);
        Instant expiresAt = Instant.now(clock).plus(ttl);
        long expires = expiresAt.getEpochSecond();
        String url = UriComponentsBuilder.fromUriString(uploadBaseUrl)
                .path(UPLOAD_PATH)
                .queryParam("key", key)
                .queryParam("contentType", contentType)
                .queryParam("contentLength", contentLength)
                .queryParam("expires", expires)
                .queryParam("signature", sign(key, contentType, contentLength, expires))
                .encode()
                .build()
                .toUriString();
        return new PresignedUpload(url, "PUT", Map.of("Content-Type", contentType), expiresAt);
    }

    /**
     * Verifies a local pre-signed upload request.
     */
    public boolean isValidSignature(String key, String contentType, long contentLength, long expires, String signature) {
        if (Instant.now(clock).getEpochSecond() > expires || signature == null) {
            return false;
        }
        return tokenHasher.matches(payload(key, contentType, contentLength, expires), signature);
    }

    @Override
    public Optional<StoredObject> stat(String key) {
        Path path = resolve(key);
        try {
            if (!Files.isRegularFile(path)) {
                return Optional.empty();
            }
            return Optional.of(new StoredObject(key, Files.size(path), Files.probeContentType(path)));
        } catch (IOException ex) {
            throw new MediaStorageException("Could not read media file metadata", ex);
        }
    }

    @Override
    public byte[] readHead(String key, int maxBytes) {
        try (InputStream in = Files.newInputStream(resolve(key))) {
            return in.readNBytes(maxBytes);
        } catch (IOException ex) {
            throw new MediaStorageException("Could not read media file", ex);
        }
    }

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException ex) {
            throw new MediaStorageException("Could not delete media file", ex);
        }
    }

    private String sign(String key, String contentType, long contentLength, long expires) {
        return tokenHasher.hash(payload(key, contentType, contentLength, expires));
    }

    private static String payload(String key, String contentType, long contentLength, long expires) {
        return "local-upload|" + key + '|' + contentType + '|' + contentLength + '|' + expires;
    }

    private Path resolve(String key) {
        if (key == null || !SAFE_KEY.matcher(key).matches() || key.contains("..")) {
            throw new IllegalArgumentException("Invalid media key");
        }
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(root)) {
            throw new IllegalArgumentException("Invalid media key");
        }
        return path;
    }
}
