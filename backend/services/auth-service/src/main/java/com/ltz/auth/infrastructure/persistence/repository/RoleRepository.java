package com.ltz.auth.infrastructure.persistence.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ltz.auth.domain.entity.Role;
import com.ltz.auth.domain.enums.RoleCode;

/** Sistem rolleri. */
public interface RoleRepository extends JpaRepository<Role, UUID> {

    /** Rolü koduyla bulur. */
    Optional<Role> findByCode(RoleCode code);
}
