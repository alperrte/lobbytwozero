package com.ltz.content.application.port;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.ltz.content.domain.enums.VoteDirection;

/**
 * Haber oyları ve etkileşim sayaçları (V200). Sayaçlar {@code contents} satırında tutulur ve oy/yorumla aynı transaction'da
 * atomik ifadelerle güncellenir; içerik satırının {@code version}/{@code updated_at} alanlarına dokunulmaz (oy vermek içeriği
 * "düzenlenmiş" yapmaz ve sıralamayı değiştirmez).
 */
public interface ContentInteractionPort {

	/** Bir içeriğin oy ve yorum sayaçları. */
	record Counts(int upvotes, int downvotes, int comments) {

		/** Sayaçları sıfır olan boş özet. */
		public static final Counts NONE = new Counts(0, 0, 0);

		/** Skor: yukarı oy eksi aşağı oy. */
		public int score() {
			return upvotes - downvotes;
		}
	}

	/** Kişinin mevcut oyu (yoksa boş). */
	Optional<VoteDirection> voteOf(UUID contentId, UUID userId);

	/**
	 * Oyu yazar ya da değiştirir ve sayaçları günceller; önceki oyu döndürür (yoksa boş). Aynı oyun tekrarı hiçbir şeyi
	 * değiştirmez.
	 */
	Optional<VoteDirection> putVote(UUID contentId, UUID userId, VoteDirection direction, Instant now);

	/** Oyu kaldırır ve sayaçları günceller; kaldırılan oyu döndürür (yoksa boş). */
	Optional<VoteDirection> removeVote(UUID contentId, UUID userId);

	/**
	 * Kişinin bu habere ilk yukarı oyu mu: {@code true} ise kayıt şimdi yazıldı ve bildirim üretilmelidir; oyu geri alıp yeniden
	 * vermek ikinci bildirim üretmez.
	 */
	boolean markUpvoteNotified(UUID contentId, UUID userId, Instant now);

	/**
	 * Görünür yorum sayacını {@code delta} kadar değiştirir (yorum eklenince +1, silinince ya da moderasyonla kaldırılınca -1,
	 * kaldırma geri alınınca +1). Atomik SQL ifadesiyle yazılır; içeriğin {@code updated_at} alanına dokunulmaz.
	 */
	void adjustCommentCount(UUID contentId, int delta);

	/** Tek içeriğin sayaçları; içerik yoksa {@link Counts#NONE}. */
	Counts counts(UUID contentId);

	/** Verilen içeriklerin sayaçları (kart listesi için tek sorgu). */
	Map<UUID, Counts> counts(Collection<UUID> contentIds);

	/** Kişinin verilen içeriklerdeki oyları (tek sorgu). */
	Map<UUID, VoteDirection> votesOf(UUID userId, Collection<UUID> contentIds);

	/** Silinen içeriğin oy ve bildirim kayıtlarını temizler. */
	void deleteForContent(UUID contentId);

	/**
	 * Silinen hesabın oylarını kaldırır (sayaçlar düşer), bildirim kayıtlarını siler ve yorumlarını anonimleştirir: metin
	 * temizlenir, durum {@code DELETED}, yazar {@code erasedAccount} olur (yanıt zinciri bozulmasın diye satır kalır).
	 */
	void eraseAccount(UUID accountId, UUID erasedAccount, Instant now);
}
