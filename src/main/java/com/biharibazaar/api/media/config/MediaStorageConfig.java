package com.biharibazaar.api.media.config;

import com.biharibazaar.api.media.storage.LocalDiskMediaStorageService;
import com.biharibazaar.api.media.storage.MediaStorageService;
import com.biharibazaar.api.media.storage.S3MediaStorageService;
import com.biharibazaar.api.security.TokenHasher;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;
import java.nio.file.Path;
import java.time.Clock;

/**
 * Chooses the storage backend from {@code app.media.storage}.
 */
@Configuration(proxyBeanMethods = false)
public class MediaStorageConfig {

    public static final String LOCAL_SERVE_PATH = "/media/";

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(prefix = "app.media", name = "storage", havingValue = "LOCAL")
    static class Local implements WebMvcConfigurer {

        private final MediaProperties properties;

        Local(MediaProperties properties) {
            this.properties = properties;
        }

        @Bean
        LocalDiskMediaStorageService localDiskMediaStorageService(TokenHasher tokenHasher, Clock clock) {
            MediaProperties.Local local = require(properties.local(), "app.media.local");
            requireText(local.rootDir(), "app.media.local.root-dir");
            requireText(local.uploadBaseUrl(), "app.media.local.upload-base-url");
            return new LocalDiskMediaStorageService(Path.of(local.rootDir()), local.uploadBaseUrl(), tokenHasher, clock);
        }

        @Override
        public void addResourceHandlers(ResourceHandlerRegistry registry) {
            String location = Path.of(properties.local().rootDir()).toAbsolutePath().normalize().toUri().toString();
            registry.addResourceHandler(LOCAL_SERVE_PATH + "**").addResourceLocations(location);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(prefix = "app.media", name = "storage", havingValue = "S3")
    static class S3 {

        @Bean(destroyMethod = "close")
        S3Client mediaS3Client(MediaProperties properties) {
            MediaProperties.S3 s3 = s3(properties);
            var builder = S3Client.builder()
                    .region(Region.of(s3.region()))
                    .credentialsProvider(credentials(s3))
                    .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(s3.pathStyleAccess()).build());
            if (s3.endpoint() != null && !s3.endpoint().isBlank()) {
                builder.endpointOverride(URI.create(s3.endpoint()));
            }
            return builder.build();
        }

        @Bean(destroyMethod = "close")
        S3Presigner mediaS3Presigner(MediaProperties properties) {
            MediaProperties.S3 s3 = s3(properties);
            var builder = S3Presigner.builder()
                    .region(Region.of(s3.region()))
                    .credentialsProvider(credentials(s3))
                    .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(s3.pathStyleAccess()).build());
            if (s3.endpoint() != null && !s3.endpoint().isBlank()) {
                builder.endpointOverride(URI.create(s3.endpoint()));
            }
            return builder.build();
        }

        @Bean
        MediaStorageService s3MediaStorageService(S3Client mediaS3Client, S3Presigner mediaS3Presigner,
                                                  MediaProperties properties) {
            return new S3MediaStorageService(mediaS3Client, mediaS3Presigner, s3(properties).bucket());
        }

        private static MediaProperties.S3 s3(MediaProperties properties) {
            MediaProperties.S3 s3 = require(properties.s3(), "app.media.s3");
            requireText(s3.bucket(), "app.media.s3.bucket");
            requireText(s3.region(), "app.media.s3.region");
            requireText(s3.accessKey(), "app.media.s3.access-key");
            requireText(s3.secretKey(), "app.media.s3.secret-key");
            return s3;
        }

        private static StaticCredentialsProvider credentials(MediaProperties.S3 s3) {
            return StaticCredentialsProvider.create(AwsBasicCredentials.create(s3.accessKey(), s3.secretKey()));
        }
    }

    private static <T> T require(T value, String property) {
        if (value == null) {
            throw new IllegalStateException(property + " must be configured");
        }
        return value;
    }

    private static void requireText(String value, String property) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(property + " must be configured");
        }
    }
}
