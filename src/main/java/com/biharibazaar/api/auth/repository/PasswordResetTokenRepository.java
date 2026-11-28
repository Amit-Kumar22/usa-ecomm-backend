package com.biharibazaar.api.auth.repository;

import com.biharibazaar.api.auth.domain.PasswordResetToken;
import com.biharibazaar.api.user.domain.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from PasswordResetToken t join fetch t.user where t.tokenHash = :tokenHash")
    Optional<PasswordResetToken> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    List<PasswordResetToken> findByUserAndUsedAtIsNull(User user);

    @Modifying(flushAutomatically = true)
    @Query("delete from PasswordResetToken t where t.user = :user")
    int deleteAllForUser(@Param("user") User user);
}
