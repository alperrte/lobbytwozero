package com.ltz.messaging.infrastructure.persistence.repository;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Bir kullanıcının eşzamanlı sohbet sabitlemelerini sıraya koyan transaction kapsamlı PostgreSQL advisory kilidi;
 * böylece iki istek birlikte sabit sohbet sınırını aşamaz.
 */
@Component
public class ConversationPinLock {

    @PersistenceContext
    private EntityManager entityManager;

    /** Yalnız çalışan bir transaction içinde çağrılabilir; kilit transaction bitince bırakılır. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void acquire(UUID userId) {
        // pg_advisory_xact_lock void döner; Hibernate void sütununu okuyamadığından sayıya sarılır.
        entityManager.createNativeQuery(
                        "select count(*) from (select pg_advisory_xact_lock(hashtextextended(:key, 0))) as locked")
                .setParameter("key", "conversation-pin:" + userId)
                .getSingleResult();
    }
}
