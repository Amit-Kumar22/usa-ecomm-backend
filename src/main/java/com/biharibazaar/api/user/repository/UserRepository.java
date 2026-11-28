package com.biharibazaar.api.user.repository;

import com.biharibazaar.api.user.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    Optional<User> findByEmail(String normalizedEmail);

    Optional<User> findByPublicId(String publicId);

    Optional<User> findByGoogleSubject(String googleSubject);

    boolean existsByEmail(String normalizedEmail);
}
