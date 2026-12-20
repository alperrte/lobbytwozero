package com.ltz.user.infrastructure.persistence.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ltz.user.domain.entity.UserConsents;

/** Açık rızalar; satırı olmayan kullanıcıda rıza yoktur. */
public interface UserConsentsRepository extends JpaRepository<UserConsents, UUID> {

    /** Birden çok kullanıcının rıza satırlarını tek sorguda okur. */
    List<UserConsents> findByUserIdIn(Collection<UUID> userIds);
}
