package com.biharibazaar.api.support;

import com.biharibazaar.api.auth.google.GoogleIdTokenVerifier;
import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.payment.gateway.PaymentGateway;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import com.biharibazaar.api.user.verification.AddressGateway;

/**
 * Base class for integration tests: full application on a random port against a real MySQL.
 * Outbound email, Google token verification and PayPal are replaced with mocks; every subclass shares one
 * application context.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
public abstract class AbstractIntegrationTest {

    public static final String BOOTSTRAP_ADMIN_EMAIL = "root@test.biharibazaar.invalid";
    public static final String BOOTSTRAP_ADMIN_PASSWORD = "Root!Passw0rd-Test";

    @MockitoBean
    protected NotificationService notificationService;

    @MockitoBean
    protected GoogleIdTokenVerifier googleIdTokenVerifier;

    @MockitoBean
    protected PaymentGateway paymentGateway;

    /** Not configured unless a test says so, so the USPS address check stays off. */
    @MockitoBean
    protected AddressGateway uspsGateway;

    @Autowired
    protected TestRestTemplate restTemplate;

    @Autowired
    protected ObjectMapper objectMapper;

    protected ApiClient api;

    @BeforeEach
    protected void setUpApiClient() {
        api = new ApiClient(restTemplate, objectMapper, notificationService);
    }
}
