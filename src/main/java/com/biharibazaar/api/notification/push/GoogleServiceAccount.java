package com.biharibazaar.api.notification.push;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

/**
 * A Google service account key file (Firebase console → Project settings → Service accounts). Signs the
 * short-lived assertion that is exchanged for an OAuth access token.
 */
public final class GoogleServiceAccount {

    private static final Duration ASSERTION_LIFETIME = Duration.ofMinutes(60);

    private final String projectId;
    private final String clientEmail;
    private final String tokenUri;
    private final PrivateKey privateKey;

    private GoogleServiceAccount(String projectId, String clientEmail, String tokenUri, PrivateKey privateKey) {
        this.projectId = projectId;
        this.clientEmail = clientEmail;
        this.tokenUri = tokenUri;
        this.privateKey = privateKey;
    }

    public static GoogleServiceAccount load(Path file, ObjectMapper objectMapper) {
        KeyFile key;
        try {
            key = objectMapper.readValue(Files.readAllBytes(file), KeyFile.class);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not read the Firebase service account file " + file, ex);
        }
        if (!"service_account".equals(key.type()) || isBlank(key.clientEmail()) || isBlank(key.privateKey())
                || isBlank(key.tokenUri())) {
            throw new IllegalStateException("The Firebase credentials file " + file + " is not a service account key");
        }
        return new GoogleServiceAccount(key.projectId(), key.clientEmail(), key.tokenUri(), parse(key.privateKey()));
    }

    public String projectId() {
        return projectId;
    }

    public String tokenUri() {
        return tokenUri;
    }

    /**
     * A JWT bearer assertion for the given scope (RFC 7523).
     */
    public String assertion(String scope, Instant now) {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(clientEmail)
                .subject(clientEmail)
                .audience(tokenUri)
                .claim("scope", scope)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plus(ASSERTION_LIFETIME)))
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
        try {
            jwt.sign(new RSASSASigner(privateKey));
        } catch (JOSEException ex) {
            throw new IllegalStateException("Could not sign the Google access token request", ex);
        }
        return jwt.serialize();
    }

    private static PrivateKey parse(String pem) {
        String base64 = pem.replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        try {
            return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new IllegalStateException("The Firebase service account private key is not a valid RSA key", ex);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private record KeyFile(
            String type,
            @JsonProperty("project_id") String projectId,
            @JsonProperty("client_email") String clientEmail,
            @JsonProperty("private_key") String privateKey,
            @JsonProperty("token_uri") String tokenUri
    ) {
    }
}
