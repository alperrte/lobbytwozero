package com.ltz.community.domain.enums;

import com.fasterxml.jackson.annotation.JsonCreator;

/**
 * Gönderi oyu (COM-06 genişletmesi). UP: yukarı oy (eski "beğeni"); DOWN: aşağı oy. Bir kullanıcının bir gönderide en
 * çok bir oyu vardır; veritabanında {@code post_likes.vote} varchar + CHECK olarak tutulur.
 */
public enum PostVote {
	UP,
	DOWN;

	/** JSON'dan yalnız tam adla kabul edilir ({@code up}, sıra numarası ve boş metin 400). */
	@JsonCreator
	public static PostVote fromJson(String value) {
		return StrictEnums.exact(PostVote.class, value);
	}
}
