package com.biharibazaar.api.user;

import com.biharibazaar.api.common.error.FieldErrorItem;
import com.biharibazaar.api.user.domain.AddressType;
import com.biharibazaar.api.user.domain.UsState;
import com.biharibazaar.api.user.service.AddressCandidate;
import com.biharibazaar.api.user.service.AddressValidationResult;
import com.biharibazaar.api.user.service.StrictFormatAddressValidationService;
import com.biharibazaar.api.user.service.UsStateDirectory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StrictFormatAddressValidationServiceTest {

    private StrictFormatAddressValidationService service;

    @BeforeEach
    void setUp() {
        UsStateDirectory directory = mock(UsStateDirectory.class);
        UsState california = state(true, "California");
        UsState puertoRico = state(false, "Puerto Rico");
        when(directory.find(anyString())).thenReturn(Optional.empty());
        when(directory.find("CA")).thenReturn(Optional.of(california));
        when(directory.find("PR")).thenReturn(Optional.of(puertoRico));
        service = new StrictFormatAddressValidationService(directory);
    }

    @Test
    void normalisesValidAddress() {
        AddressValidationResult result = service.validate(candidate("  221  Baker   St ", " ca ", "940431234"));

        assertThat(result.isValid()).isTrue();
        assertThat(result.normalized().line1()).isEqualTo("221 Baker St");
        assertThat(result.normalized().stateCode()).isEqualTo("CA");
        assertThat(result.normalized().zip()).isEqualTo("94043-1234");
        assertThat(result.normalized().line2()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"PO Box 12", "P.O. Box 12", "p o box 99", "Post Office Box 7", "POB 4"})
    void rejectsPoBoxes(String line1) {
        assertThat(codes(service.validate(candidate(line1, "CA", "94043")))).contains("line1:PoBox");
    }

    @Test
    void rejectsUnknownAndNonShippableStates() {
        assertThat(codes(service.validate(candidate("1 Main St", "ZZ", "94043")))).contains("state:UsState");
        assertThat(codes(service.validate(candidate("1 Main St", "PR", "00901")))).contains("state:Shippable");
    }

    @ParameterizedTest
    @ValueSource(strings = {"9404", "940431", "ABCDE", "94043-12"})
    void rejectsMalformedZip(String zip) {
        assertThat(codes(service.validate(candidate("1 Main St", "CA", zip)))).contains("zip:Pattern");
    }

    @Test
    void rejectsNonUsPhoneAndOddCity() {
        AddressCandidate candidate = new AddressCandidate(AddressType.HOME, "Asha", "+919876543210", "1 Main St",
                null, "City<script>", "CA", "94043");
        assertThat(codes(service.validate(candidate))).contains("phone:Pattern", "city:Pattern");
    }

    private static AddressCandidate candidate(String line1, String state, String zip) {
        return new AddressCandidate(AddressType.HOME, "Asha Kumari", "+14155550123", line1, "  ", "Mountain View",
                state, zip);
    }

    private static java.util.List<String> codes(AddressValidationResult result) {
        return result.errors().stream().map((FieldErrorItem e) -> e.field() + ":" + e.code()).toList();
    }

    private static UsState state(boolean shippable, String name) {
        UsState state = mock(UsState.class);
        when(state.isShippable()).thenReturn(shippable);
        when(state.getName()).thenReturn(name);
        return state;
    }
}
