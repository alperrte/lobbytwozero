package com.ltz.community.domain.entity;

import java.io.Serializable;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Forum takibinin bileşik anahtarı: bir kullanıcı bir forumu en çok bir kez takip eder. */
@Embeddable
public record ForumFollowId(
		@Column(name = "forum_id", nullable = false, updatable = false) UUID forumId,
		@Column(name = "user_id", nullable = false, updatable = false) UUID userId) implements Serializable {
}
