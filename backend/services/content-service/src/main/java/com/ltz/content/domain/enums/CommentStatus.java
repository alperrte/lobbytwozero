package com.ltz.content.domain.enums;

/**
 * Haber yorumunun durumu (V200): {@code VISIBLE} görünür; {@code DELETED} yazarınca silindi (metin temizlenir, yanıtları
 * varsa yer tutucu kalır); {@code REMOVED} moderatör ya da yönetici tarafından kaldırıldı (metin gösterilmez).
 */
public enum CommentStatus {
	VISIBLE,
	DELETED,
	REMOVED
}
