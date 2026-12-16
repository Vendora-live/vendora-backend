package com.vendora.account.internal;

import com.vendora.account.domain.RecoveryCode;
import com.vendora.account.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface RecoveryCodeRepository extends JpaRepository<RecoveryCode, Long> {

    List<RecoveryCode> findByUserAndUsedAtIsNull(User user);

    long countByUserAndUsedAtIsNull(User user);

    @Modifying
    @Query("DELETE FROM RecoveryCode c WHERE c.user = :user")
    void deleteAllByUser(@Param("user") User user);

    /** Atomic claim: returns 1 only for the caller that flips used_at from null (no double use under races). */
    @Modifying
    @Query("UPDATE RecoveryCode c SET c.usedAt = :now WHERE c.id = :id AND c.usedAt IS NULL")
    int markUsed(@Param("id") Long id, @Param("now") LocalDateTime now);
}
