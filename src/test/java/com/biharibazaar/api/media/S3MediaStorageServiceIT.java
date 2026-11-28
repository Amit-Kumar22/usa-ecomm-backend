package com.biharibazaar.api.media;

import com.biharibazaar.api.media.storage.PresignedUpload;
import com.biharibazaar.api.media.storage.S3MediaStorageService;
import com.biharibazaar.api.media.storage.StoredObject;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the S3 implementation against Adobe S3Mock, an S3-compatible server, through the same
 * endpoint-override path used for Cloudflare R2 and DigitalOcean Spaces.
 */
@Testcontainers
class S3MediaStorageServiceIT {

    private static final String BUCKET = "media-test";
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10};

    @Container
    static final GenericContainer<?> S3 = new GenericContainer<>("adobe/s3mock:5.2.3")
            .withExposedPorts(9090)
            .waitingFor(Wait.forHttp("/").forPort(9090).forStatusCode(200));

    private static S3Client client;
    private static S3Presigner presigner;
    private static S3MediaStorageService storage;

    @BeforeAll
    static void setUp() {
        StaticCredentialsProvider credentials = StaticCredentialsProvider.create(
                AwsBasicCredentials.create("test-access-key", "test-secret-key"));
        URI endpoint = URI.create("http://" + S3.getHost() + ":" + S3.getMappedPort(9090));
        S3Configuration pathStyle = S3Configuration.builder().pathStyleAccessEnabled(true).build();
        client = S3Client.builder().endpointOverride(endpoint).region(Region.US_EAST_1)
                .credentialsProvider(credentials).serviceConfiguration(pathStyle).build();
        presigner = S3Presigner.builder().endpointOverride(endpoint).region(Region.US_EAST_1)
                .credentialsProvider(credentials).serviceConfiguration(pathStyle).build();
        client.createBucket(CreateBucketRequest.builder().bucket(BUCKET).build());
        storage = new S3MediaStorageService(client, presigner, BUCKET);
    }

    @AfterAll
    static void tearDown() {
        presigner.close();
        client.close();
    }

    @Test
    void putStatReadAndDelete() {
        String key = "media/2026/11/direct.jpg";
        storage.put(key, "image/jpeg", new ByteArrayInputStream(JPEG), JPEG.length);

        Optional<StoredObject> stored = storage.stat(key);
        assertThat(stored).isPresent();
        assertThat(stored.get().sizeBytes()).isEqualTo(JPEG.length);
        assertThat(stored.get().contentType()).isEqualTo("image/jpeg");
        assertThat(client.headObject(HeadObjectRequest.builder().bucket(BUCKET).key(key).build()).cacheControl())
                .contains("immutable");
        assertThat(storage.readHead(key, 4)).containsExactly((byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0);

        storage.delete(key);
        assertThat(storage.stat(key)).isEmpty();
    }

    @Test
    void presignedPutUploadsDirectly() throws Exception {
        String key = "media/2026/11/presigned.jpg";
        PresignedUpload upload = storage.presignPut(key, "image/jpeg", JPEG.length, Duration.ofMinutes(5));
        assertThat(upload.method()).isEqualTo("PUT");

        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(upload.url()))
                .PUT(HttpRequest.BodyPublishers.ofByteArray(JPEG));
        upload.headers().forEach(request::header);
        HttpResponse<String> response = HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);

        assertThat(storage.stat(key)).map(StoredObject::sizeBytes).contains((long) JPEG.length);
    }

    @Test
    void missingObjectIsEmpty() {
        assertThat(storage.stat("media/none.jpg")).isEmpty();
    }
}
