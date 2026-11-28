package com.biharibazaar.api.user.repository;

import com.biharibazaar.api.user.domain.Address;
import com.biharibazaar.api.user.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AddressRepository extends JpaRepository<Address, Long> {

    List<Address> findByUserAndDeletedAtIsNullOrderByDefaultAddressDescUpdatedAtDesc(User user);

    Optional<Address> findByPublicIdAndUserAndDeletedAtIsNull(String publicId, User user);

    Optional<Address> findByUserAndDefaultAddressTrueAndDeletedAtIsNull(User user);

    long countByUserAndDeletedAtIsNull(User user);

    List<Address> findByUser(User user);
}
