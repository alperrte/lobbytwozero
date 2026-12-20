package com.ltz.community.domain.exception;

/** Gönderi yok, silinmiş ya da çağıran için görünmüyorsa (gizli, gizli forum, engelleme) fırlatılır; varlığı sızdırmamak için hepsi aynı 404 ile yanıtlanır. */
public class PostNotFoundException extends RuntimeException {

	public PostNotFoundException() {
		super("Post not found.");
	}
}
