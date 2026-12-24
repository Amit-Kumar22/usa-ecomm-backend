package com.biharibazaar.api.user.verification;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SmartyClientTest {

    private MockRestServiceServer streetServer;
    private MockRestServiceServer zipServer;
    private SmartyClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder street = RestClient.builder().baseUrl("https://street.test");
        RestClient.Builder zip = RestClient.builder().baseUrl("https://zip.test");
        streetServer = MockRestServiceServer.bindTo(street).build();
        zipServer = MockRestServiceServer.bindTo(zip).build();
        client = new SmartyClient(street.build(), zip.build(), new SmartyProperties("id-1", "token-1",
                "https://street.test", "https://zip.test", Duration.ofSeconds(1), Duration.ofSeconds(1)));
    }

    @Test
    void mapsAVerifiedAddressWithUnit() {
        streetServer.expect(once(), requestTo(startsWith("https://street.test/street-address?")))
                .andExpect(queryParam("auth-id", "id-1"))
                .andExpect(queryParam("auth-token", "token-1"))
                .andExpect(queryParam("street", "12%20main%20street"))
                .andExpect(queryParam("secondary", "Apt%204"))
                .andExpect(queryParam("match", "invalid"))
                .andRespond(withSuccess("""
                        [{"delivery_line_1":"12 Main St Apt 4","components":{"primary_number":"12","street_name":"Main",
                          "street_suffix":"St","secondary_number":"4","secondary_designator":"Apt","city_name":"Edison",
                          "state_abbreviation":"NJ","zipcode":"08817","plus4_code":"1234"},
                          "metadata":{"rdi":"Commercial"},
                          "analysis":{"dpv_match_code":"Y","dpv_footnotes":"AABB","dpv_cmra":"N","dpv_vacant":"N",
                          "footnotes":"L#N#"}}]""", MediaType.APPLICATION_JSON));

        AddressGateway.Result result = client.standardize(new AddressGateway.Query("12 main street", "Apt 4", "Edison",
                "NJ", "08817"));
        assertThat(result.found()).isTrue();
        assertThat(result.dpv()).isEqualTo("Y");
        assertThat(result.address().line1()).isEqualTo("12 Main St");
        assertThat(result.address().line2()).isEqualTo("Apt 4");
        assertThat(result.address().zip()).isEqualTo("08817-1234");
        assertThat(result.business()).isTrue();
        assertThat(result.notes()).containsExactly("Standardised abbreviations");
        streetServer.verify();
    }

    @Test
    void unitRulesAndNotFound() {
        assertThat(SmartyClient.dpv("D", "AAN1")).isEqualTo("D");
        assertThat(SmartyClient.dpv("D", "AABB")).isEqualTo("Y");
        assertThat(SmartyClient.dpv("S", "AAC1")).isEqualTo("S");
        assertThat(SmartyClient.dpv("S", "AABBCC")).isEqualTo("Y");
        assertThat(SmartyClient.dpv("N", "A1")).isNull();
        assertThat(SmartyClient.dpv(null, "")).isNull();

        streetServer.expect(once(), requestTo(startsWith("https://street.test/street-address?")))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        assertThat(client.standardize(new AddressGateway.Query("1 Nowhere Rd", null, "Edison", "NJ", "08817")).found())
                .isFalse();
    }

    @Test
    void zipLookupAndRefusals() {
        zipServer.expect(once(), requestTo(startsWith("https://zip.test/lookup?")))
                .andExpect(queryParam("zipcode", "10001"))
                .andRespond(withSuccess("""
                        [{"input_index":0,"city_states":[{"city":"Manhattan","state_abbreviation":"NY"},
                          {"city":"New York","state_abbreviation":"NY"}],
                          "zipcodes":[{"zipcode":"10001","default_city":"New York"}]}]""", MediaType.APPLICATION_JSON));
        zipServer.expect(once(), requestTo(startsWith("https://zip.test/lookup?")))
                .andRespond(withSuccess("""
                        [{"input_index":0,"status":"invalid_zipcode","reason":"Invalid ZIP Code."}]""",
                        MediaType.APPLICATION_JSON));
        zipServer.expect(once(), requestTo(startsWith("https://zip.test/lookup?")))
                .andRespond(withStatus(HttpStatus.PAYMENT_REQUIRED));

        assertThat(client.cityState("10001")).get().extracting(AddressGateway.CityState::city).isEqualTo("New York");
        assertThat(client.cityState("00000")).isEmpty();
        assertThatThrownBy(() -> client.cityState("10002")).isInstanceOf(AddressCheckUnavailableException.class)
                .hasMessageContaining("402").hasMessageNotContaining("token-1")
                .satisfies(ex -> assertThat(((AddressCheckUnavailableException) ex).backOff()).isFalse());
        zipServer.verify();
    }
}
