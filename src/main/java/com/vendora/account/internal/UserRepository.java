package com.vendora.account.internal;

import com.vendora.account.domain.User;
import com.vendora.account.domain.RoleType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    Page<User> findAllByRoleType(RoleType role, Pageable pageable);

    Page<User> findAllByEmailContainingIgnoreCase(String email, Pageable pageable);
}
