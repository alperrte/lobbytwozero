package com.ltz.content.domain.enums;

/**
 * Kategori türü: {@code PLATFORM} (PC, PlayStation...), {@code TOPIC} (güncelleme, e-spor...) ya da {@code GENRE} (oyun türü:
 * aksiyon, RPG...; V200). Oyunun kendisi kategori değildir; {@code contents.game_id} ile bağlanır.
 */
public enum CategoryKind {
	PLATFORM,
	TOPIC,
	GENRE
}
