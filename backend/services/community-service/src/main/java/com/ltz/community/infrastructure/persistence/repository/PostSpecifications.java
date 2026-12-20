package com.ltz.community.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import com.ltz.community.application.port.FeedOrder;
import com.ltz.community.application.port.PostSearchCriteria;
import com.ltz.community.application.port.PostSearchCriteria.FeedPosition;
import com.ltz.community.domain.entity.Forum;
import com.ltz.community.domain.entity.ForumFollow;
import com.ltz.community.domain.entity.Post;
import com.ltz.community.domain.enums.ForumStatus;
import com.ltz.community.domain.enums.GameContentType;
import com.ltz.community.domain.enums.PostSort;
import com.ltz.community.domain.enums.PostStatus;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

/** Gönderi akışı sorgusu; tüm değerler parametre olarak bağlanır, sıralama alanları sabittir (SQL birleştirme yok). */
public final class PostSpecifications {

	private static final char LIKE_ESCAPE = '\\';
	private static final String CREATED_AT = "createdAt";
	private static final String POPULARITY_SCORE = "popularityScore";
	private static final String LIKE_COUNT = "likeCount";
	private static final String REPOST_COUNT = "repostCount";
	private static final String ID = "id";
	private static final String FORUM_ID = "forumId";
	private static final String STATUS = "status";
	private static final String AUTHOR_ID = "authorId";

	private PostSpecifications() {
	}

	/**
	 * Akış koşulları: istenen durumlar, gizli forum konularının dışlanması, forum/takip/yazar/metin/oyun/kategori/tarih
	 * süzgeçleri ve (varsa) keyset konumu. Verilmeyen süzgeç eklenmez.
	 */
	public static Specification<Post> matching(PostSearchCriteria criteria) {
		return (root, query, cb) -> {
			List<Predicate> predicates = new ArrayList<>();
			predicates.add(root.get(STATUS).in(criteria.statuses()));
			predicates.add(inVisibleForumOrNone(root, query.subquery(Integer.class), cb));
			if (criteria.forumId() != null) {
				predicates.add(cb.equal(root.<UUID>get(FORUM_ID), criteria.forumId()));
			}
			if (criteria.followerId() != null) {
				predicates.add(inFollowedForum(root, query.subquery(Integer.class), cb, criteria.followerId()));
			}
			addAuthorFilters(predicates, root, cb, criteria);
			addContentFilters(predicates, root, cb, criteria);
			addCreatedBetween(predicates, root, cb, criteria.createdFrom(), criteria.createdTo());
			if (criteria.after() != null) {
				predicates.add(after(cb, root, criteria.sort(), criteria.after()));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
	}

	/**
	 * Oyuna bağlı türlü içerik listesi (GAME-11). Görünürlük kuralları akışla aynıdır ve liste ile toplam sayı aynı
	 * koşuldan hesaplanır: yalnız VISIBLE, gizli forumda olmayan, yazarı çağıranla engelleme ilişkisinde olmayan içerik.
	 * {@code type} null ise üç türün tümü (türsüz gönderiler asla) listelenir.
	 */
	public static Specification<Post> gameContent(UUID gameId, GameContentType type, Set<UUID> excludedAuthorIds) {
		return (root, query, cb) -> {
			List<Predicate> predicates = new ArrayList<>();
			predicates.add(cb.equal(root.get(STATUS), PostStatus.VISIBLE));
			predicates.add(inVisibleForumOrNone(root, query.subquery(Integer.class), cb));
			predicates.add(cb.equal(root.<UUID>get("gameId"), gameId));
			predicates.add(type == null ? cb.isNotNull(root.get("contentType")) : cb.equal(root.get("contentType"), type));
			if (!excludedAuthorIds.isEmpty()) {
				predicates.add(cb.not(root.get(AUTHOR_ID).in(excludedAuthorIds)));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
	}

	/** Engellenen yazarlar dışarıda kalır; yazar verilirse yalnız onun gönderileri. */
	private static void addAuthorFilters(List<Predicate> predicates, Root<Post> root, CriteriaBuilder cb,
			PostSearchCriteria criteria) {
		if (!criteria.excludedAuthorIds().isEmpty()) {
			predicates.add(cb.not(root.get(AUTHOR_ID).in(criteria.excludedAuthorIds())));
		}
		if (criteria.authorId() != null) {
			predicates.add(cb.equal(root.<UUID>get(AUTHOR_ID), criteria.authorId()));
		}
	}

	/** Metin, oyun ve kategori süzgeçleri; verilmeyen süzgeç uygulanmaz. */
	private static void addContentFilters(List<Predicate> predicates, Root<Post> root, CriteriaBuilder cb,
			PostSearchCriteria criteria) {
		if (criteria.text() != null) {
			// ix_posts_body_trgm (gin, lower(body) gin_trgm_ops) bu ifadeyi kullanır.
			predicates.add(cb.like(cb.lower(root.<String>get("body")), containsPattern(criteria.text()), LIKE_ESCAPE));
		}
		if (criteria.gameId() != null) {
			predicates.add(cb.equal(root.<UUID>get("gameId"), criteria.gameId()));
		}
		if (criteria.category() != null) {
			predicates.add(cb.equal(root.get("category"), criteria.category()));
		}
	}

	/** Oluşturulma zamanı aralığı: {@code from} dahil, {@code to} hariç; null sınır uygulanmaz. */
	private static void addCreatedBetween(List<Predicate> predicates, Root<Post> root, CriteriaBuilder cb, Instant from,
			Instant to) {
		if (from != null) {
			predicates.add(cb.greaterThanOrEqualTo(root.<Instant>get(CREATED_AT), from));
		}
		if (to != null) {
			predicates.add(cb.lessThan(root.<Instant>get(CREATED_AT), to));
		}
	}

	/** Gizli (HIDDEN) bir forumun konuları hiçbir listede görünmez; forum dışı gönderiler etkilenmez. */
	private static Predicate inVisibleForumOrNone(Root<Post> root, Subquery<Integer> visibleForum, CriteriaBuilder cb) {
		Root<Forum> forum = visibleForum.from(Forum.class);
		visibleForum.select(cb.literal(1)).where(
				cb.equal(forum.get("id"), root.get(FORUM_ID)),
				cb.equal(forum.get(STATUS), ForumStatus.VISIBLE));
		return cb.or(cb.isNull(root.get(FORUM_ID)), cb.exists(visibleForum));
	}

	/**
	 * Yalnız kullanıcının takip ettiği forumların konuları (ix_forum_follows_user_created_at); forum dışı gönderi
	 * (forum_id null) EXISTS koşulunu sağlamaz. Forumun görünürlüğü ayrıca {@link #inVisibleForumOrNone} ile denetlenir.
	 */
	private static Predicate inFollowedForum(Root<Post> root, Subquery<Integer> follow, CriteriaBuilder cb, UUID userId) {
		Root<ForumFollow> followed = follow.from(ForumFollow.class);
		follow.select(cb.literal(1)).where(
				cb.equal(followed.get("id").get(FORUM_ID), root.get(FORUM_ID)),
				cb.equal(followed.get("id").get("userId"), userId));
		return cb.exists(follow);
	}

	/**
	 * Sıralamadaki anahtar sırasına göre "bu konumdan sonra" koşulu (keyset): ilk anahtarda ileride olan ya da ilk
	 * anahtarda eşit olup sonraki anahtarlarda ileride olan kayıtlar. Son anahtar kimliktir, böylece koşul kesindir.
	 */
	private static Predicate after(CriteriaBuilder cb, Root<Post> root, FeedOrder order, FeedPosition after) {
		List<Bound> bounds = new ArrayList<>(order.keys().size() + 1);
		for (PostSort key : order.keys()) {
			bounds.add(bound(cb, root, key, after));
		}
		Path<UUID> id = root.get(ID);
		bounds.add(new Bound(order.ascending() ? cb.greaterThan(id, after.id()) : cb.lessThan(id, after.id()), null));
		Predicate result = bounds.getLast().beyond();
		for (int index = bounds.size() - 2; index >= 0; index--) {
			Bound bound = bounds.get(index);
			result = cb.or(bound.beyond(), cb.and(bound.same(), result));
		}
		return result;
	}

	/** Sıralama anahtarı için konuma göre "ileride" ve "eşit" koşullarını üretir (zaman anahtarları yöne, sayaçlar azalana göre). */
	private static Bound bound(CriteriaBuilder cb, Root<Post> root, PostSort key, FeedPosition at) {
		return switch (key) {
			case NEWEST -> new Bound(cb.lessThan(root.<Instant>get(CREATED_AT), at.createdAt()),
					cb.equal(root.get(CREATED_AT), at.createdAt()));
			case OLDEST -> new Bound(cb.greaterThan(root.<Instant>get(CREATED_AT), at.createdAt()),
					cb.equal(root.get(CREATED_AT), at.createdAt()));
			case POPULAR -> descending(cb, root.get(POPULARITY_SCORE), at.score());
			case MOST_LIKED -> descending(cb, root.get(LIKE_COUNT), at.likes());
			case MOST_REPOSTED -> descending(cb, root.get(REPOST_COUNT), at.reposts());
		};
	}

	/** Azalan sayaç anahtarı: "ileride" daha küçük sayaç demektir. */
	private static Bound descending(CriteriaBuilder cb, Expression<Integer> count, int value) {
		return new Bound(cb.lessThan(count, value), cb.equal(count, value));
	}

	/** Bir sıralama anahtarı için "ileride" ve "eşit" koşulları. */
	private record Bound(Predicate beyond, Predicate same) {
	}

	/** Ölçütler öncelik sırasıyla; en sonda kimlik (zaman yönüyle aynı yönde) eşitlikte sırayı kararlı kılar. */
	public static Sort sort(FeedOrder order) {
		List<Sort.Order> orders = new ArrayList<>(order.keys().size() + 1);
		for (PostSort key : order.keys()) {
			orders.add(switch (key) {
				case NEWEST -> Sort.Order.desc(CREATED_AT);
				case OLDEST -> Sort.Order.asc(CREATED_AT);
				case POPULAR -> Sort.Order.desc(POPULARITY_SCORE);
				case MOST_LIKED -> Sort.Order.desc(LIKE_COUNT);
				case MOST_REPOSTED -> Sort.Order.desc(REPOST_COUNT);
			});
		}
		orders.add(order.ascending() ? Sort.Order.asc(ID) : Sort.Order.desc(ID));
		return Sort.by(orders);
	}

	/** Kullanıcı metnindeki LIKE joker karakterleri (%, _) ve kaçış karakteri düz metin olarak aranır. */
	static String containsPattern(String text) {
		String escaped = text.toLowerCase(Locale.ROOT)
				.replace("\\", "\\\\")
				.replace("%", "\\%")
				.replace("_", "\\_");
		return "%" + escaped + "%";
	}
}
