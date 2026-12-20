package com.ltz.community.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import com.ltz.community.application.port.ForumSearchCriteria;
import com.ltz.community.domain.entity.Forum;
import com.ltz.community.domain.entity.ForumFollow;
import com.ltz.community.domain.enums.ForumStatus;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

/**
 * Herkese açık forum listesi: yalnız VISIBLE forumlar, isteğe bağlı oyun filtresi, başlık/oyun araması ve takip
 * filtresi, eskiden yeniye keyset. Tüm değerler parametre olarak bağlanır (SQL birleştirme yok).
 */
public final class ForumSpecifications {

	private static final String CREATED_AT = "createdAt";
	private static final String ID = "id";
	private static final String GAME_ID = "gameId";
	private static final char LIKE_ESCAPE = '\\';

	private ForumSpecifications() {
	}

	/**
	 * Kriterlere uyan VISIBLE forumlar: oyun, başlık/oyun araması, takip durumu (EXISTS alt sorgusu) ve keyset konumu
	 * koşulları yalnız verildiğinde eklenir.
	 */
	public static Specification<Forum> visible(ForumSearchCriteria criteria) {
		return (root, query, cb) -> {
			List<Predicate> predicates = new ArrayList<>();
			predicates.add(cb.equal(root.get("status"), ForumStatus.VISIBLE));
			if (criteria.gameId() != null) {
				predicates.add(cb.equal(root.<UUID>get(GAME_ID), criteria.gameId()));
			}
			Predicate search = search(root, cb, criteria.text(), criteria.gameIds());
			if (search != null) {
				predicates.add(search);
			}
			if (criteria.followerId() != null && criteria.followed() != null) {
				Subquery<Integer> follow = query.subquery(Integer.class);
				Root<ForumFollow> followed = follow.from(ForumFollow.class);
				follow.select(cb.literal(1)).where(
						cb.equal(followed.get(ID).get("forumId"), root.get(ID)),
						cb.equal(followed.get(ID).get("userId"), criteria.followerId()));
				predicates.add(Boolean.TRUE.equals(criteria.followed()) ? cb.exists(follow) : cb.not(cb.exists(follow)));
			}
			if (criteria.afterCreatedAt() != null) {
				predicates.add(cb.or(
						cb.greaterThan(root.<Instant>get(CREATED_AT), criteria.afterCreatedAt()),
						cb.and(cb.equal(root.get(CREATED_AT), criteria.afterCreatedAt()),
								cb.greaterThan(root.<UUID>get(ID), criteria.afterId()))));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
	}

	/** Başlık araması ve oyun eşlemesi; ikisi birlikteyse VEYA. Hiçbiri yoksa null (koşul eklenmez). */
	private static Predicate search(Root<Forum> root, CriteriaBuilder cb, String text, Set<UUID> gameIds) {
		Predicate byTitle = text == null ? null
				: cb.like(cb.lower(root.<String>get("title")), PostSpecifications.containsPattern(text), LIKE_ESCAPE);
		Predicate byGame = gameIds.isEmpty() ? null : root.<UUID>get(GAME_ID).in(gameIds);
		if (byTitle != null && byGame != null) {
			return cb.or(byTitle, byGame);
		}
		return byTitle != null ? byTitle : byGame;
	}

	/** Eskiden yeniye sıra; eşit zamanda kimlik kararlı sırayı sağlar (keyset ile aynı anahtarlar). */
	public static Sort oldestFirst() {
		return Sort.by(Sort.Order.asc(CREATED_AT), Sort.Order.asc(ID));
	}
}
