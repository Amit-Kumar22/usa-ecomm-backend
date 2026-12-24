package com.biharibazaar.api.user.verification;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class UspsClientTest {

    private static final String TOKEN_OK = """
            {"access_token":"tok-1","token_type":"Bearer","expires_in":28799}""";

    private MockRestServiceServer server;
    private UspsClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://usps.test");
        server = MockRestServiceServer.bindTo(builder).build();
        UspsProperties properties = new UspsProperties("id-1", "secret-1", "https://usps.test", Duration.ofSeconds(1),
                Duration.ofSeconds(1));
        client = new UspsClient(builder.build(), properties,
                Clock.fixed(Instant.parse("2026-12-24T10:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void standardizesWithOneTokenForSeveralCalls() {
        server.expect(once(), requestTo("https://usps.test/oauth2/v3/token")).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.grant_type").value("client_credentials"))
                .andExpect(jsonPath("$.client_id").value("id-1"))
                .andRespond(withSuccess(TOKEN_OK, MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo(org.hamcrest.Matchers.startsWith("https://usps.test/addresses/v3/address?")))
                .andExpect(header("Authorization", "Bearer tok-1"))
                .andExpect(queryParam("streetAddress", "12%20Main%20Street"))
                .andExpect(queryParam("secondaryAddress", "Apt%204"))
                .andExpect(queryParam("ZIPCode", "08817"))
                .andRespond(withSuccess("""
                        {"address":{"streetAddress":"12 MAIN ST","secondaryAddress":"APT 4","city":"EDISON",
                         "state":"NJ","ZIPCode":"08817","ZIPPlus4":"1234"},
                         "additionalInfo":{"DPVConfirmation":"Y","business":"N","DPVVacant":"Y","DPVCMRA":"N"},
                         "corrections":[{"code":"","text":""}],"matches":[{"code":"31","text":"Single Response - exact match"}],
                         "warnings":[]}""", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("https://usps.test/addresses/v3/city-state?ZIPCode=10001"))
                .andExpect(header("Authorization", "Bearer tok-1"))
                .andRespond(withSuccess("""
                        {"city":"NEW YORK","state":"NY","ZIPCode":"10001"}""", MediaType.APPLICATION_JSON));

        AddressGateway.Result result = client.standardize(new AddressGateway.Query("12 Main Street", "Apt 4", "Edison", "NJ",
                "08817"));
        assertThat(result.found()).isTrue();
        assertThat(result.dpv()).isEqualTo("Y");
        assertThat(result.address().zip()).isEqualTo("08817-1234");
        assertThat(result.address().line2()).isEqualTo("APT 4");
        assertThat(result.vacant()).isTrue();
        assertThat(result.business()).isFalse();
        assertThat(result.notes()).containsExactly("Single Response - exact match");
        assertThat(client.cityState("10001")).get().extracting(AddressGateway.CityState::city).isEqualTo("NEW YORK");
        server.verify();
    }

    @Test
    void notFoundRetriedTokenAndUnavailable() {
        server.expect(once(), requestTo("https://usps.test/oauth2/v3/token"))
                .andRespond(withSuccess(TOKEN_OK, MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo(org.hamcrest.Matchers.startsWith("https://usps.test/addresses/v3/address?")))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        // an expired token is renewed once
        server.expect(once(), requestTo("https://usps.test/addresses/v3/city-state?ZIPCode=99999"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        server.expect(once(), requestTo("https://usps.test/oauth2/v3/token"))
                .andRespond(withSuccess(TOKEN_OK.replace("tok-1", "tok-2"), MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("https://usps.test/addresses/v3/city-state?ZIPCode=99999"))
                .andExpect(header("Authorization", "Bearer tok-2"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(once(), requestTo("https://usps.test/addresses/v3/city-state?ZIPCode=10001"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThat(client.standardize(new AddressGateway.Query("1 Nowhere Rd", null, "Edison", "NJ", "08817")).found())
                .isFalse();
        assertThat(client.cityState("99999")).isEmpty();
        assertThatThrownBy(() -> client.cityState("10001")).isInstanceOf(AddressCheckUnavailableException.class)
                .satisfies(ex -> assertThat(((AddressCheckUnavailableException) ex).backOff()).isTrue());
        server.verify();
    }

    @Test
    void refusedCredentialsAreReportedWithoutTheSecret() {
        server.expect(once(), requestTo("https://usps.test/oauth2/v3/token"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        assertThatThrownBy(client::ping).isInstanceOf(AddressCheckUnavailableException.class)
                .hasMessage("USPS refused the credentials")
                .hasMessageNotContaining("secret-1");
    }
}
