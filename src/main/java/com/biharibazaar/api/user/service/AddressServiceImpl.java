package com.biharibazaar.api.user.service;

import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.user.domain.Address;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.dto.AddressRequest;
import com.biharibazaar.api.user.dto.AddressResponse;
import com.biharibazaar.api.user.mapper.AddressMapper;
import com.biharibazaar.api.user.repository.AddressRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AddressServiceImpl implements AddressService {

    private final AddressRepository addressRepository;
    private final AddressValidationService addressValidationService;
    private final AddressMapper addressMapper;
    private final UserLookup userLookup;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<AddressResponse> list(String userPublicId) {
        User user = userLookup.requireActiveCaller(userPublicId);
        return addressMapper.toResponses(liveAddresses(user));
    }

    @Override
    @Transactional(readOnly = true)
    public AddressResponse get(String userPublicId, String addressPublicId) {
        User user = userLookup.requireActiveCaller(userPublicId);
        return addressMapper.toResponse(requireOwned(user, addressPublicId));
    }

    @Override
    @Transactional
    public AddressResponse create(String userPublicId, AddressRequest request) {
        User user = userLookup.requireActiveCaller(userPublicId);
        if (addressRepository.countByUserAndDeletedAtIsNull(user) >= MAX_ADDRESSES_PER_USER) {
            throw new BusinessRuleException(ErrorCode.ADDRESS_LIMIT_REACHED,
                    "An address book can hold at most " + MAX_ADDRESSES_PER_USER + " addresses.");
        }
        Address address = new Address(user, validated(request));
        boolean makeDefault = Boolean.TRUE.equals(request.defaultAddress())
                || addressRepository.findByUserAndDefaultAddressTrueAndDeletedAtIsNull(user).isEmpty();
        if (makeDefault) {
            clearCurrentDefault(user);
            address.markDefault(true);
        }
        return addressMapper.toResponse(addressRepository.save(address));
    }

    /**
     * Applies the new details. {@code defaultAddress=true} makes it the default; {@code false} on the
     * current default is ignored, because a non-empty address book always has a default — set another
     * address as default instead.
     */
    @Override
    @Transactional
    public AddressResponse update(String userPublicId, String addressPublicId, AddressRequest request) {
        User user = userLookup.requireActiveCaller(userPublicId);
        Address address = requireOwned(user, addressPublicId);
        address.update(validated(request));
        if (Boolean.TRUE.equals(request.defaultAddress()) && !address.isDefaultAddress()) {
            clearCurrentDefault(user);
            address.markDefault(true);
        }
        return addressMapper.toResponse(addressRepository.saveAndFlush(address));
    }

    @Override
    @Transactional
    public AddressResponse setDefault(String userPublicId, String addressPublicId) {
        User user = userLookup.requireActiveCaller(userPublicId);
        Address address = requireOwned(user, addressPublicId);
        if (!address.isDefaultAddress()) {
            clearCurrentDefault(user);
            address.markDefault(true);
        }
        return addressMapper.toResponse(addressRepository.saveAndFlush(address));
    }

    @Override
    @Transactional
    public void delete(String userPublicId, String addressPublicId) {
        User user = userLookup.requireActiveCaller(userPublicId);
        Address address = requireOwned(user, addressPublicId);
        boolean wasDefault = address.isDefaultAddress();
        address.softDelete(Instant.now(clock));
        addressRepository.saveAndFlush(address);
        if (wasDefault) {
            liveAddresses(user).stream().findFirst().ifPresent(next -> next.markDefault(true));
        }
    }

    private List<Address> liveAddresses(User user) {
        return addressRepository.findByUserAndDeletedAtIsNullOrderByDefaultAddressDescUpdatedAtDesc(user);
    }

    private Address requireOwned(User user, String addressPublicId) {
        return addressRepository.findByPublicIdAndUserAndDeletedAtIsNull(addressPublicId, user)
                .orElseThrow(() -> NotFoundException.of("Address", addressPublicId));
    }

    /**
     * Unsets the current default and flushes immediately, so the unique "one default per user"
     * constraint never sees two defaults at once.
     */
    private void clearCurrentDefault(User user) {
        addressRepository.findByUserAndDefaultAddressTrueAndDeletedAtIsNull(user).ifPresent(current -> {
            current.markDefault(false);
            addressRepository.saveAndFlush(current);
        });
    }

    private Address.AddressDetails validated(AddressRequest request) {
        AddressValidationResult result = addressValidationService.validate(new AddressCandidate(
                request.addressType(), request.fullName(), request.phone(), request.line1(), request.line2(),
                request.city(), request.state(), request.zip()));
        if (!result.isValid()) {
            throw new ValidationException("The address is not valid.", result.errors());
        }
        return result.normalized();
    }
}
