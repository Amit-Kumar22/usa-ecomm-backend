package com.biharibazaar.api.user.mapper;

import com.biharibazaar.api.user.domain.Address;
import com.biharibazaar.api.user.domain.UsState;
import com.biharibazaar.api.user.dto.AddressResponse;
import com.biharibazaar.api.user.dto.UsStateResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper
public interface AddressMapper {

    @Mapping(target = "state", source = "stateCode")
    @Mapping(target = "country", source = "countryCode")
    AddressResponse toResponse(Address address);

    List<AddressResponse> toResponses(List<Address> addresses);

    UsStateResponse toResponse(UsState state);
}
