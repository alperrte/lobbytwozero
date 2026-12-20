package com.ltz.community.domain.entity;

import java.time.Instant;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Kullanıcının bir forumu takibi (V188). Takip arkadaşlıktan bağımsızdır ve yalnız Community'ye aittir. Kayıtlar
 * eşzamanlı isteklerde mükerrer oluşmasın diye {@code ForumFollowRepository} üzerindeki
 * {@code insert ... on conflict do nothing} ile eklenir; bu varlık okuma ve şema doğrulaması içindir.
 */
@Entity
@Table(name = "forum_follows")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ForumFollow {

	@EmbeddedId
	private ForumFollowId id;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;
}
